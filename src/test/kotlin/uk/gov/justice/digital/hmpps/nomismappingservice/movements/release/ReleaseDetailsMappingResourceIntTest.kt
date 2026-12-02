package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release

import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.IntegrationTestBase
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

  private fun WebTestClient.getReleaseDetailsMapping(nomisBookingId: Long) = get()
    .uri("/mapping/release-schedule/nomis-id/$nomisBookingId")
    .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
    .exchange()
}
