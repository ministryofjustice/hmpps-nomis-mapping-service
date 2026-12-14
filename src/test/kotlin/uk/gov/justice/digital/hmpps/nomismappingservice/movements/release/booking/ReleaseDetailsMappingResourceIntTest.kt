package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.ParameterizedTypeReference
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.nomismappingservice.helper.TestDuplicateErrorResponse
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.isDuplicateMapping
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.DPS_CREATED
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.MIGRATED
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.NOMIS_CREATED
import java.time.LocalDateTime
import java.util.UUID

class ReleaseDetailsMappingResourceIntTest(
  @Autowired private val repository: ReleaseDetailsMappingRepository,
) : IntegrationTestBase() {

  @Nested
  @DisplayName("GET /mapping/release-schedule/nomis-id/{nomisBookingId}")
  inner class GetReleaseDetailsMappingByNomisBookingId {

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class HappyPath {
      val mapping = ReleaseDetailsMapping(
        nomisBookingId = 12345L,
        dpsId = UUID.randomUUID(),
        label = "2026-12-02T10:00:00",
        mappingType = ReleaseDetailsMappingType.MIGRATED,
        whenUpdated = LocalDateTime.now(),
      )

      @Test
      fun `should get release details mapping by NOMIS booking ID`() = runTest {
        repository.save(mapping)

        webTestClient.getReleaseDetailsMapping(mapping.nomisBookingId)
          .expectStatus().isOk
          .expectBody<ReleaseDetailsMappingDto>()
          .returnResult().responseBody!!
          .apply {
            assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
            assertThat(dpsId).isEqualTo(mapping.dpsId)
            assertThat(mappingType).isEqualTo(ReleaseDetailsMappingType.MIGRATED)
          }
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when mapping does not exist`() {
        webTestClient.getReleaseDetailsMapping(12345L)
          .expectStatus().isNotFound
      }
    }

    @Nested
    inner class Security {

      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/nomis-id/12345")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/nomis-id/12345")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/nomis-id/12345")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }
  }

  @Nested
  @DisplayName("GET /mapping/release-schedule/dps-id/{dpsId}")
  inner class GetReleaseDetailsMappingByDpsId {

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {

      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/dps-id/${UUID.randomUUID()}")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/dps-id/${UUID.randomUUID()}")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/dps-id/${UUID.randomUUID()}")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when mapping does not exist`() {
        webTestClient.getReleaseDetailsMappingByDpsId(UUID.randomUUID())
          .expectStatus().isNotFound
      }

      @Test
      fun `should return bad request when DPS id is not a UUID`() {
        webTestClient.get()
          .uri("/mapping/release-schedule/dps-id/not-a-uuid")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      val mapping = ReleaseDetailsMapping(
        nomisBookingId = 12345L,
        dpsId = UUID.randomUUID(),
        label = "2026-12-02T10:00:00",
        mappingType = ReleaseDetailsMappingType.MIGRATED,
        whenUpdated = LocalDateTime.now(),
      )

      @Test
      fun `should get release details mapping by DPS ID`() = runTest {
        repository.save(mapping)

        webTestClient.getReleaseDetailsMappingByDpsId(mapping.dpsId)
          .expectStatus().isOk
          .expectBody<ReleaseDetailsMappingDto>()
          .returnResult().responseBody!!
          .apply {
            assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
            assertThat(dpsId).isEqualTo(mapping.dpsId)
            assertThat(mappingType).isEqualTo(ReleaseDetailsMappingType.MIGRATED)
          }
      }
    }
  }

  @Nested
  @DisplayName("PUT /mapping/release-schedule")
  inner class UpsertReleaseDetailsMapping {

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class HappyPath {
      private val nomisBookingId = 12345L
      private val dpsId = UUID.randomUUID()

      @Test
      fun `should create mapping when none exists for the booking`() = runTest {
        webTestClient.upsertReleaseDetailsMapping(ReleaseDetailsMappingDto(nomisBookingId, dpsId, NOMIS_CREATED))
          .expectStatus().isOk

        repository.findById(nomisBookingId)!!.apply {
          assertThat(this.dpsId).isEqualTo(dpsId)
          assertThat(mappingType).isEqualTo(NOMIS_CREATED)
          assertThat(whenCreated).isNotNull()
          assertThat(whenUpdated).isNull()
        }
      }

      @Test
      fun `should replace DPS id and mapping type when the booking is already mapped`() = runTest {
        repository.save(ReleaseDetailsMapping(nomisBookingId, dpsId, mappingType = NOMIS_CREATED))
        val newDpsId = UUID.randomUUID()

        webTestClient.upsertReleaseDetailsMapping(ReleaseDetailsMappingDto(nomisBookingId, newDpsId, DPS_CREATED))
          .expectStatus().isOk

        repository.findById(nomisBookingId)!!.apply {
          assertThat(this.dpsId).isEqualTo(newDpsId)
          assertThat(mappingType).isEqualTo(DPS_CREATED)
          assertThat(whenUpdated).isNotNull()
        }
        assertThat(repository.count()).isEqualTo(1)
      }

      @Test
      fun `should be a no-op when the same mapping is sent again`() = runTest {
        val request = ReleaseDetailsMappingDto(nomisBookingId, dpsId, NOMIS_CREATED)
        webTestClient.upsertReleaseDetailsMapping(request).expectStatus().isOk
        val saved = repository.findById(nomisBookingId)!!

        webTestClient.upsertReleaseDetailsMapping(request).expectStatus().isOk

        assertThat(repository.findById(nomisBookingId)).isEqualTo(saved)
        assertThat(repository.findById(nomisBookingId)!!.whenUpdated).isNull()
        assertThat(repository.count()).isEqualTo(1)
      }
    }

    @Nested
    inner class ConcurrentRequests {
      private val concurrentRequests = 16
      private val rounds = 5

      @Test
      fun `should accept identical concurrent requests for an unmapped booking`() = runBlocking<Unit> {
        repeat(rounds) { round ->
          val nomisBookingId = 20000L + round
          val request = ReleaseDetailsMappingDto(nomisBookingId, UUID.randomUUID(), NOMIS_CREATED)

          val statuses = concurrently { webTestClient.upsertReleaseDetailsMapping(request).returnResult<Any>().status }

          assertThat(statuses).allMatch { it == HttpStatus.OK }
          assertThat(repository.findById(nomisBookingId)!!.toMappingDto()).isEqualTo(request)
          assertThat(repository.findById(nomisBookingId)!!.whenUpdated).isNull()
        }
        assertThat(repository.count()).isEqualTo(rounds.toLong())
      }

      private suspend fun <T> concurrently(call: () -> T): List<T> = coroutineScope {
        List(concurrentRequests) { async(Dispatchers.IO) { call() } }.awaitAll()
      }
    }

    @Nested
    inner class Duplicate {
      private val existing = ReleaseDetailsMapping(11111L, UUID.randomUUID(), mappingType = MIGRATED)

      @Test
      fun `should reject a DPS id that is mapped to a different booking`() = runTest {
        repository.save(existing)
        val duplicate = ReleaseDetailsMappingDto(22222L, existing.dpsId, NOMIS_CREATED)

        webTestClient.upsertReleaseDetailsMapping(duplicate)
          .expectStatus().isDuplicateMapping
          .expectBody(object : ParameterizedTypeReference<TestDuplicateErrorResponse>() {})
          .returnResult().responseBody!!
          .apply {
            assertThat(moreInfo.existing)
              .containsEntry("nomisBookingId", existing.nomisBookingId.toInt())
              .containsEntry("dpsId", existing.dpsId.toString())
              .containsEntry("mappingType", MIGRATED.toString())
            assertThat(moreInfo.duplicate)
              .containsEntry("nomisBookingId", duplicate.nomisBookingId.toInt())
              .containsEntry("dpsId", duplicate.dpsId.toString())
              .containsEntry("mappingType", NOMIS_CREATED.toString())
          }

        assertThat(repository.count()).isEqualTo(1)
        assertThat(repository.findById(existing.nomisBookingId)!!.dpsId).isEqualTo(existing.dpsId)
      }

      @Test
      fun `should reject re-mapping a booking to a DPS id mapped to a different booking`() = runTest {
        val other = ReleaseDetailsMapping(22222L, UUID.randomUUID(), mappingType = NOMIS_CREATED)
        repository.save(existing)
        repository.save(other)

        webTestClient.upsertReleaseDetailsMapping(ReleaseDetailsMappingDto(other.nomisBookingId, existing.dpsId, DPS_CREATED))
          .expectStatus().isDuplicateMapping

        assertThat(repository.findById(other.nomisBookingId)!!.dpsId).isEqualTo(other.dpsId)
        assertThat(repository.findById(other.nomisBookingId)!!.mappingType).isEqualTo(NOMIS_CREATED)
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when required fields are missing`() {
        webTestClient.put()
          .uri("/mapping/release-schedule")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue("""{"nomisBookingId": 12345}""")
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `should return bad request for an unknown mapping type`() {
        webTestClient.put()
          .uri("/mapping/release-schedule")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue("""{"nomisBookingId": 12345, "dpsId": "${UUID.randomUUID()}", "mappingType": "BANANAS"}""")
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class Security {
      private val request = ReleaseDetailsMappingDto(12345L, UUID.randomUUID(), NOMIS_CREATED)

      @Test
      fun `access not authorised when no authority`() {
        webTestClient.put()
          .uri("/mapping/release-schedule")
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(request)
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.put()
          .uri("/mapping/release-schedule")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(request)
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.put()
          .uri("/mapping/release-schedule")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(request)
          .exchange()
          .expectStatus().isForbidden
      }
    }
  }

  private fun WebTestClient.getReleaseDetailsMapping(nomisBookingId: Long) = get()
    .uri("/mapping/release-schedule/nomis-id/$nomisBookingId")
    .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
    .exchange()

  private fun WebTestClient.getReleaseDetailsMappingByDpsId(dpsId: UUID) = get()
    .uri("/mapping/release-schedule/dps-id/$dpsId")
    .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
    .exchange()

  private fun WebTestClient.upsertReleaseDetailsMapping(mapping: ReleaseDetailsMappingDto) = put()
    .uri("/mapping/release-schedule")
    .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
    .contentType(MediaType.APPLICATION_JSON)
    .bodyValue(mapping)
    .exchange()
}
