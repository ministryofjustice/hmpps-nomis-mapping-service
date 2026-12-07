package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.nomismappingservice.helper.TestDuplicateErrorResponse
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.isDuplicateMapping
import uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus.LegalStatusMappingType.DPS_CREATED
import uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus.LegalStatusMappingType.MIGRATED
import uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus.LegalStatusMappingType.NOMIS_CREATED
import java.util.UUID

class LegalStatusMappingResourceIntTest(
  @Autowired private val repository: LegalStatusMappingRepository,
) : IntegrationTestBase() {

  @Nested
  @DisplayName("POST /mapping/legal-status")
  inner class CreateLegalStatusMapping {
    private val mapping = ImprisonmentStatusMappingDto(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 1,
      mappingType = NOMIS_CREATED,
    )

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/legal-status")
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapping)
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/legal-status")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapping)
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/legal-status")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapping)
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when required fields are missing`() {
        webTestClient.createLegalStatusMappingJson("""{"nomisBookingId": 12345, "nomisSequenceNumber": 1}""")
          .expectStatus().isBadRequest
      }

      @Test
      fun `should return bad request when DPS id is not a UUID`() {
        webTestClient.createLegalStatusMappingJson("""{"dpsId": "not-a-uuid", "nomisBookingId": 12345, "nomisSequenceNumber": 1}""")
          .expectStatus().isBadRequest
      }

      @Test
      fun `should return bad request for an unknown mapping type`() {
        webTestClient.createLegalStatusMappingJson(
          """{"dpsId": "${UUID.randomUUID()}", "nomisBookingId": 12345, "nomisSequenceNumber": 1, "mappingType": "BANANAS"}""",
        )
          .expectStatus().isBadRequest
      }

      @Test
      fun `should return bad request when label is too long`() {
        webTestClient.createLegalStatusMapping(mapping.copy(label = "x".repeat(21)))
          .expectStatus().isBadRequest
      }

      @Test
      fun `should reject a NOMIS id that is already mapped to a different DPS id`() = runTest {
        val duplicate = mapping.copy(dpsId = UUID.randomUUID(), mappingType = MIGRATED)
        webTestClient.createLegalStatusMapping(mapping).expectStatus().isCreated

        webTestClient.createLegalStatusMapping(duplicate)
          .expectStatus().isDuplicateMapping
          .expectBody<TestDuplicateErrorResponse>()
          .returnResult().responseBody!!
          .apply {
            assertThat(moreInfo.existing)
              .containsEntry("dpsId", mapping.dpsId.toString())
              .containsEntry("nomisBookingId", mapping.nomisBookingId.toInt())
              .containsEntry("nomisSequenceNumber", mapping.nomisSequenceNumber)
              .containsEntry("mappingType", mapping.mappingType.toString())
            assertThat(moreInfo.duplicate)
              .containsEntry("dpsId", duplicate.dpsId.toString())
              .containsEntry("nomisBookingId", duplicate.nomisBookingId.toInt())
              .containsEntry("nomisSequenceNumber", duplicate.nomisSequenceNumber)
              .containsEntry("mappingType", duplicate.mappingType.toString())
          }

        assertThat(repository.count()).isEqualTo(1)
      }

      @Test
      fun `should reject a DPS id that is already mapped to a different NOMIS id`() = runTest {
        val duplicate = mapping.copy(nomisSequenceNumber = 2, mappingType = MIGRATED)
        webTestClient.createLegalStatusMapping(mapping).expectStatus().isCreated

        webTestClient.createLegalStatusMapping(duplicate)
          .expectStatus().isDuplicateMapping
          .expectBody<TestDuplicateErrorResponse>()
          .returnResult().responseBody!!
          .apply {
            assertThat(moreInfo.existing)
              .containsEntry("dpsId", mapping.dpsId.toString())
              .containsEntry("nomisSequenceNumber", mapping.nomisSequenceNumber)
            assertThat(moreInfo.duplicate)
              .containsEntry("dpsId", duplicate.dpsId.toString())
              .containsEntry("nomisSequenceNumber", duplicate.nomisSequenceNumber)
          }

        assertThat(repository.count()).isEqualTo(1)
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should create mapping`() = runTest {
        webTestClient.createLegalStatusMapping(mapping.copy(label = "2026-12-07T10:00:00"))
          .expectStatus().isCreated

        with(repository.findById(mapping.dpsId)!!) {
          assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
          assertThat(nomisSequenceNumber).isEqualTo(mapping.nomisSequenceNumber)
          assertThat(mappingType).isEqualTo(NOMIS_CREATED)
          assertThat(label).isEqualTo("2026-12-07T10:00:00")
          assertThat(whenCreated).isNotNull()
        }
      }

      @Test
      fun `should default mapping type to DPS_CREATED`() = runTest {
        webTestClient.createLegalStatusMappingJson(
          """{"dpsId": "${mapping.dpsId}", "nomisBookingId": 12345, "nomisSequenceNumber": 1}""",
        )
          .expectStatus().isCreated

        assertThat(repository.findById(mapping.dpsId)!!.mappingType).isEqualTo(DPS_CREATED)
      }

      @Test
      fun `should accept the same mapping being sent again`() = runTest {
        webTestClient.createLegalStatusMapping(mapping).expectStatus().isCreated
        webTestClient.createLegalStatusMapping(mapping).expectStatus().isCreated

        assertThat(repository.count()).isEqualTo(1)
      }
    }

    private fun WebTestClient.createLegalStatusMappingJson(json: String) = post()
      .uri("/mapping/legal-status")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(json)
      .exchange()
  }

  @Nested
  @DisplayName("POST /mapping/legal-status/batch")
  inner class CreateLegalStatusMappings {
    private val mappings = listOf(
      ImprisonmentStatusMappingDto(dpsId = UUID.randomUUID(), nomisBookingId = 12345L, nomisSequenceNumber = 1, label = "2026-12-07T10:00:00", mappingType = MIGRATED),
      ImprisonmentStatusMappingDto(dpsId = UUID.randomUUID(), nomisBookingId = 12345L, nomisSequenceNumber = 2, label = "2026-12-07T10:00:00", mappingType = MIGRATED),
      ImprisonmentStatusMappingDto(dpsId = UUID.randomUUID(), nomisBookingId = 67890L, nomisSequenceNumber = 1, label = "2026-12-07T10:00:00", mappingType = MIGRATED),
    )

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/legal-status/batch")
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mappings)
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/legal-status/batch")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mappings)
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/legal-status/batch")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mappings)
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when required fields are missing`() {
        webTestClient.createLegalStatusMappingsJson("""[{"nomisBookingId": 12345, "nomisSequenceNumber": 1}]""")
          .expectStatus().isBadRequest
      }

      @Test
      fun `should return bad request when a label is too long`() = runTest {
        webTestClient.createLegalStatusMappings(listOf(mappings[0], mappings[1].copy(label = "x".repeat(21))))
          .expectStatus().isBadRequest

        assertThat(repository.count()).isEqualTo(0)
      }

      @Test
      fun `should reject the batch when a NOMIS id is already mapped`() = runTest {
        val existing = LegalStatusMapping(dpsId = UUID.randomUUID(), nomisBookingId = 12345L, nomisSequenceNumber = 2, mappingType = NOMIS_CREATED)
        repository.save(existing)

        webTestClient.createLegalStatusMappings(mappings)
          .expectStatus().isDuplicateMapping
          .expectBody<TestDuplicateErrorResponse>()
          .returnResult().responseBody!!
          .apply {
            assertThat(moreInfo.existing)
              .containsEntry("dpsId", existing.dpsId.toString())
              .containsEntry("nomisBookingId", existing.nomisBookingId.toInt())
              .containsEntry("nomisSequenceNumber", existing.nomisSequenceNumber)
            assertThat(moreInfo.duplicate)
              .containsEntry("dpsId", mappings[1].dpsId.toString())
              .containsEntry("nomisBookingId", mappings[1].nomisBookingId.toInt())
              .containsEntry("nomisSequenceNumber", mappings[1].nomisSequenceNumber)
          }

        assertThat(repository.count()).isEqualTo(1)
      }

      @Test
      fun `should reject the batch when a DPS id is already mapped`() = runTest {
        val existing = LegalStatusMapping(dpsId = mappings[2].dpsId, nomisBookingId = 99999L, nomisSequenceNumber = 1, mappingType = NOMIS_CREATED)
        repository.save(existing)

        webTestClient.createLegalStatusMappings(mappings)
          .expectStatus().isDuplicateMapping
          .expectBody<TestDuplicateErrorResponse>()
          .returnResult().responseBody!!
          .apply {
            assertThat(moreInfo.existing)
              .containsEntry("dpsId", existing.dpsId.toString())
              .containsEntry("nomisBookingId", existing.nomisBookingId.toInt())
            assertThat(moreInfo.duplicate)
              .containsEntry("dpsId", mappings[2].dpsId.toString())
              .containsEntry("nomisBookingId", mappings[2].nomisBookingId.toInt())
          }

        assertThat(repository.count()).isEqualTo(1)
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should create all mappings`() = runTest {
        webTestClient.createLegalStatusMappings(mappings)
          .expectStatus().isCreated

        assertThat(repository.count()).isEqualTo(3)
        mappings.forEach { mapping ->
          with(repository.findById(mapping.dpsId)!!) {
            assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
            assertThat(nomisSequenceNumber).isEqualTo(mapping.nomisSequenceNumber)
            assertThat(label).isEqualTo(mapping.label)
            assertThat(mappingType).isEqualTo(MIGRATED)
            assertThat(whenCreated).isNotNull()
          }
        }
      }

      @Test
      fun `should accept an empty batch`() = runTest {
        webTestClient.createLegalStatusMappings(listOf())
          .expectStatus().isCreated

        assertThat(repository.count()).isEqualTo(0)
      }
    }

    private fun WebTestClient.createLegalStatusMappings(mappings: List<ImprisonmentStatusMappingDto>) = post()
      .uri("/mapping/legal-status/batch")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(mappings)
      .exchange()

    private fun WebTestClient.createLegalStatusMappingsJson(json: String) = post()
      .uri("/mapping/legal-status/batch")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(json)
      .exchange()
  }

  @Nested
  @DisplayName("GET /mapping/legal-status/nomis-booking-id/{bookingId}/nomis-sequence/{sequence}")
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  inner class GetLegalStatusMappingByNomisId {
    private val mapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 2,
      label = "2026-12-07T10:00:00",
      mappingType = MIGRATED,
    )

    @BeforeAll
    fun setUp() = runTest {
      repository.save(mapping)
      repository.save(LegalStatusMapping(dpsId = UUID.randomUUID(), nomisBookingId = 12345L, nomisSequenceNumber = 1, mappingType = NOMIS_CREATED))
    }

    @AfterAll
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when no mapping exists for the sequence`() {
        webTestClient.getLegalStatusMapping(12345L, 3)
          .expectStatus().isNotFound
      }

      @Test
      fun `should return not found when no mapping exists for the booking`() {
        webTestClient.getLegalStatusMapping(99999L, 2)
          .expectStatus().isNotFound
      }

      @Test
      fun `should return bad request when sequence is not a number`() {
        webTestClient.get()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/BANANAS")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should get mapping by NOMIS booking id and sequence`() {
        webTestClient.getLegalStatusMapping(mapping.nomisBookingId, mapping.nomisSequenceNumber)
          .expectStatus().isOk
          .expectBody<ImprisonmentStatusMappingDto>()
          .returnResult().responseBody!!
          .apply {
            assertThat(dpsId).isEqualTo(mapping.dpsId)
            assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
            assertThat(nomisSequenceNumber).isEqualTo(mapping.nomisSequenceNumber)
            assertThat(label).isEqualTo(mapping.label)
            assertThat(mappingType).isEqualTo(MIGRATED)
            assertThat(whenCreated).isNotNull()
          }
      }
    }

    private fun WebTestClient.getLegalStatusMapping(nomisBookingId: Long, nomisSequenceNumber: Int) = get()
      .uri("/mapping/legal-status/nomis-booking-id/$nomisBookingId/nomis-sequence/$nomisSequenceNumber")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .exchange()
  }

  @Nested
  @DisplayName("DELETE /mapping/legal-status/nomis-booking-id/{bookingId}/nomis-sequence/{sequence}")
  inner class DeleteLegalStatusMappingByNomisId {
    private val mapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 2,
      mappingType = NOMIS_CREATED,
    )
    private val otherSequenceMapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 1,
      mappingType = NOMIS_CREATED,
    )

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/nomis-booking-id/12345/nomis-sequence/2")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when booking id is not a number`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/nomis-booking-id/BANANAS/nomis-sequence/2")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should delete only the mapping for the booking and sequence`() = runTest {
        repository.save(mapping)
        repository.save(otherSequenceMapping)

        webTestClient.deleteLegalStatusMapping(mapping.nomisBookingId, mapping.nomisSequenceNumber)
          .expectStatus().isNoContent

        assertThat(repository.findById(mapping.dpsId)).isNull()
        assertThat(repository.findById(otherSequenceMapping.dpsId)).isNotNull()
      }

      @Test
      fun `should succeed when the mapping does not exist`() {
        webTestClient.deleteLegalStatusMapping(99999L, 1)
          .expectStatus().isNoContent
      }
    }

    private fun WebTestClient.deleteLegalStatusMapping(nomisBookingId: Long, nomisSequenceNumber: Int) = delete()
      .uri("/mapping/legal-status/nomis-booking-id/$nomisBookingId/nomis-sequence/$nomisSequenceNumber")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .exchange()
  }

  @Nested
  @DisplayName("GET /mapping/legal-status/dps-id/{dpsId}")
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  inner class GetLegalStatusMappingByDpsId {
    private val mapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 2,
      label = "2026-12-07T10:00:00",
      mappingType = MIGRATED,
    )

    @BeforeAll
    fun setUp() = runTest {
      repository.save(mapping)
      repository.save(LegalStatusMapping(dpsId = UUID.randomUUID(), nomisBookingId = 12345L, nomisSequenceNumber = 1, mappingType = NOMIS_CREATED))
    }

    @AfterAll
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when no mapping exists for the DPS id`() {
        webTestClient.getLegalStatusMapping(UUID.randomUUID())
          .expectStatus().isNotFound
      }

      @Test
      fun `should return bad request when DPS id is not a UUID`() {
        webTestClient.get()
          .uri("/mapping/legal-status/dps-id/BANANAS")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should get mapping by DPS id`() {
        webTestClient.getLegalStatusMapping(mapping.dpsId)
          .expectStatus().isOk
          .expectBody<ImprisonmentStatusMappingDto>()
          .returnResult().responseBody!!
          .apply {
            assertThat(dpsId).isEqualTo(mapping.dpsId)
            assertThat(nomisBookingId).isEqualTo(mapping.nomisBookingId)
            assertThat(nomisSequenceNumber).isEqualTo(mapping.nomisSequenceNumber)
            assertThat(label).isEqualTo(mapping.label)
            assertThat(mappingType).isEqualTo(MIGRATED)
            assertThat(whenCreated).isNotNull()
          }
      }
    }

    private fun WebTestClient.getLegalStatusMapping(dpsId: UUID) = get()
      .uri("/mapping/legal-status/dps-id/$dpsId")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .exchange()
  }

  @Nested
  @DisplayName("DELETE /mapping/legal-status/dps-id/{dpsId}")
  inner class DeleteLegalStatusMappingByDpsId {
    private val mapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 2,
      mappingType = NOMIS_CREATED,
    )
    private val otherMapping = LegalStatusMapping(
      dpsId = UUID.randomUUID(),
      nomisBookingId = 12345L,
      nomisSequenceNumber = 1,
      mappingType = NOMIS_CREATED,
    )

    @AfterEach
    fun tearDown() = runTest {
      repository.deleteAll()
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/dps-id/${mapping.dpsId}")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when DPS id is not a UUID`() {
        webTestClient.delete()
          .uri("/mapping/legal-status/dps-id/BANANAS")
          .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `should delete only the mapping for the DPS id`() = runTest {
        repository.save(mapping)
        repository.save(otherMapping)

        webTestClient.deleteLegalStatusMapping(mapping.dpsId)
          .expectStatus().isNoContent

        assertThat(repository.findById(mapping.dpsId)).isNull()
        assertThat(repository.findById(otherMapping.dpsId)).isNotNull()
      }

      @Test
      fun `should succeed when the mapping does not exist`() {
        webTestClient.deleteLegalStatusMapping(UUID.randomUUID())
          .expectStatus().isNoContent
      }
    }

    private fun WebTestClient.deleteLegalStatusMapping(dpsId: UUID) = delete()
      .uri("/mapping/legal-status/dps-id/$dpsId")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .exchange()
  }

  private fun WebTestClient.createLegalStatusMapping(mapping: ImprisonmentStatusMappingDto) = post()
    .uri("/mapping/legal-status")
    .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
    .contentType(MediaType.APPLICATION_JSON)
    .bodyValue(mapping)
    .exchange()
}
