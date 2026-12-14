@file:Suppress("ktlint:standard:property-naming")

package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.migration

import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.reactive.function.BodyInserters
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.isDuplicateMapping
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.MIGRATED
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.NOMIS_CREATED
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking.ReleaseDetailsMapping
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking.ReleaseDetailsMappingRepository
import java.util.UUID

class ReleaseDetailsMigrationResourceIntTest(
  @Autowired private val mappingRepository: ReleaseDetailsMappingRepository,
  @Autowired private val migrationRepository: ReleaseDetailsMigrationRepository,
) : IntegrationTestBase() {

  @Nested
  @DisplayName("PUT /mapping/release-schedule/migrate")
  inner class Migrate {
    private val MIGRATION_ID = "some_migration_id"
    private val NOMIS_OFFENDER_NO = "A1234BC"
    private val NOMIS_BOOKING_ID = 12345L
    private val DPS_ID = UUID.randomUUID()
    private val NOMIS_OLD_BOOKING_ID = 12344L
    private val DPS_OLD_ID = UUID.randomUUID()

    @BeforeEach
    fun clearDatabase() = runTest {
      mappingRepository.deleteAll()
      migrationRepository.deleteAll()
    }

    fun mappingsRequest() = ReleaseDetailsMappingsDto(
      offenderNo = NOMIS_OFFENDER_NO,
      migrationId = MIGRATION_ID,
      bookings = listOf(
        ReleaseDetailsBookingMappingDto(bookingId = NOMIS_BOOKING_ID, dpsId = DPS_ID),
        ReleaseDetailsBookingMappingDto(bookingId = NOMIS_OLD_BOOKING_ID, dpsId = DPS_OLD_ID),
      ),
    )

    fun WebTestClient.putMappings(mappings: ReleaseDetailsMappingsDto = mappingsRequest()) = put()
      .uri("/mapping/release-schedule/migrate")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .body(BodyInserters.fromValue(mappings))
      .exchange()

    fun WebTestClient.saveMappings(mappings: ReleaseDetailsMappingsDto = mappingsRequest()) {
      putMappings(mappings).expectStatus().isCreated
    }

    @Nested
    inner class HappyPath {
      @BeforeEach
      fun setUp() {
        webTestClient.saveMappings()
      }

      @Test
      fun `should save migration mapping`() = runTest {
        assertThat(migrationRepository.findById(NOMIS_OFFENDER_NO)!!.label).isEqualTo(MIGRATION_ID)
      }

      @Test
      fun `should save release details mappings`() = runTest {
        with(mappingRepository.findById(NOMIS_BOOKING_ID)!!) {
          assertThat(dpsId).isEqualTo(DPS_ID)
          assertThat(label).isEqualTo(MIGRATION_ID)
          assertThat(mappingType).isEqualTo(MIGRATED)
        }
        with(mappingRepository.findById(NOMIS_OLD_BOOKING_ID)!!) {
          assertThat(dpsId).isEqualTo(DPS_OLD_ID)
          assertThat(label).isEqualTo(MIGRATION_ID)
          assertThat(mappingType).isEqualTo(MIGRATED)
        }
      }

      @Test
      fun `should recreate mappings if they already exist`() = runTest {
        val newMigrationId = "new_migration_id"
        val newDpsId = UUID.randomUUID()

        // The initial mappings were saved in the setup - call the endpoint again for one booking
        webTestClient.saveMappings(
          ReleaseDetailsMappingsDto(
            offenderNo = NOMIS_OFFENDER_NO,
            migrationId = newMigrationId,
            bookings = listOf(ReleaseDetailsBookingMappingDto(bookingId = NOMIS_BOOKING_ID, dpsId = newDpsId)),
          ),
        )

        with(mappingRepository.findById(NOMIS_BOOKING_ID)!!) {
          assertThat(dpsId).isEqualTo(newDpsId)
          assertThat(label).isEqualTo(newMigrationId)
        }
        assertThat(migrationRepository.findById(NOMIS_OFFENDER_NO)!!.label).isEqualTo(newMigrationId)
        assertThat(mappingRepository.findByDpsId(DPS_ID)).isNull()

        // Mappings for bookings not in the request are left alone
        assertThat(mappingRepository.findById(NOMIS_OLD_BOOKING_ID)!!.label).isEqualTo(MIGRATION_ID)
      }

      @Test
      fun `should recreate mappings with the same DPS ids`() = runTest {
        webTestClient.saveMappings()

        assertThat(mappingRepository.findById(NOMIS_BOOKING_ID)!!.dpsId).isEqualTo(DPS_ID)
        assertThat(mappingRepository.findById(NOMIS_OLD_BOOKING_ID)!!.dpsId).isEqualTo(DPS_OLD_ID)
      }
    }

    @Nested
    inner class NoBookings {
      @Test
      fun `should save migration mapping when there are no bookings`() = runTest {
        mappingRepository.save(ReleaseDetailsMapping(NOMIS_BOOKING_ID, DPS_ID, "some_other_label", MIGRATED))

        webTestClient.saveMappings(ReleaseDetailsMappingsDto(NOMIS_OFFENDER_NO, listOf(), MIGRATION_ID))

        assertThat(migrationRepository.findById(NOMIS_OFFENDER_NO)!!.label).isEqualTo(MIGRATION_ID)
        assertThat(mappingRepository.findById(NOMIS_BOOKING_ID)).isNotNull
      }
    }

    @Nested
    inner class Duplicate {
      @Test
      fun `should reject a DPS id mapped to a different booking and change nothing`() = runTest {
        val otherBookingId = 99999L
        mappingRepository.save(ReleaseDetailsMapping(NOMIS_BOOKING_ID, UUID.randomUUID(), "old_label", NOMIS_CREATED))
        mappingRepository.save(ReleaseDetailsMapping(otherBookingId, DPS_ID, "other_label", MIGRATED))

        webTestClient.putMappings().expectStatus().isDuplicateMapping

        assertThat(mappingRepository.findById(NOMIS_BOOKING_ID)!!.label).isEqualTo("old_label")
        assertThat(mappingRepository.findById(otherBookingId)!!.dpsId).isEqualTo(DPS_ID)
        assertThat(mappingRepository.findById(NOMIS_OLD_BOOKING_ID)).isNull()
        assertThat(migrationRepository.findById(NOMIS_OFFENDER_NO)).isNull()
      }
    }

    @Nested
    inner class Security {
      val mappings = ReleaseDetailsMappingsDto(NOMIS_OFFENDER_NO, listOf(), MIGRATION_ID)

      @Test
      fun `access not authorised when no authority`() {
        webTestClient.put()
          .uri("/mapping/release-schedule/migrate")
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.put()
          .uri("/mapping/release-schedule/migrate")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.put()
          .uri("/mapping/release-schedule/migrate")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }
    }
  }

  @Nested
  @DisplayName("POST /mapping/release-schedule/nomis-booking-ids/get-list")
  inner class GetMappingsByBookingIds {
    private val NOMIS_BOOKING_ID = 12345L
    private val DPS_ID = UUID.randomUUID()
    private val NOMIS_OTHER_BOOKING_ID = 12344L
    private val DPS_OTHER_ID = UUID.randomUUID()
    private val NOMIS_UNREQUESTED_BOOKING_ID = 12343L

    @BeforeEach
    fun setUp() = runTest {
      mappingRepository.deleteAll()
      mappingRepository.save(ReleaseDetailsMapping(NOMIS_BOOKING_ID, DPS_ID, "some_label", MIGRATED))
      mappingRepository.save(ReleaseDetailsMapping(NOMIS_OTHER_BOOKING_ID, DPS_OTHER_ID, null, NOMIS_CREATED))
      mappingRepository.save(ReleaseDetailsMapping(NOMIS_UNREQUESTED_BOOKING_ID, UUID.randomUUID(), "some_label", MIGRATED))
    }

    private fun WebTestClient.getMappings(bookingIds: List<Long>) = post()
      .uri("/mapping/release-schedule/nomis-booking-ids/get-list")
      .headers(setAuthorisation(roles = listOf("NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .body(BodyInserters.fromValue(bookingIds))
      .exchange()
      .expectStatus().isOk
      .expectBodyList(ReleaseDetailsBookingMappingDto::class.java)
      .returnResult().responseBody!!

    @Nested
    inner class HappyPath {
      @Test
      fun `should return mappings for the requested bookings only`() {
        val mappings = webTestClient.getMappings(listOf(NOMIS_BOOKING_ID, NOMIS_OTHER_BOOKING_ID))

        assertThat(mappings).containsExactlyInAnyOrder(
          ReleaseDetailsBookingMappingDto(bookingId = NOMIS_BOOKING_ID, dpsId = DPS_ID),
          ReleaseDetailsBookingMappingDto(bookingId = NOMIS_OTHER_BOOKING_ID, dpsId = DPS_OTHER_ID),
        )
      }

      @Test
      fun `should omit bookings with no mappings`() {
        val mappings = webTestClient.getMappings(listOf(NOMIS_BOOKING_ID, 99999L))

        assertThat(mappings.map { it.bookingId }).containsExactly(NOMIS_BOOKING_ID)
      }

      @Test
      fun `should return empty list when no bookings requested`() {
        assertThat(webTestClient.getMappings(listOf())).isEmpty()
      }
    }

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/release-schedule/nomis-booking-ids/get-list")
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(listOf(NOMIS_BOOKING_ID)))
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/release-schedule/nomis-booking-ids/get-list")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(listOf(NOMIS_BOOKING_ID)))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/release-schedule/nomis-booking-ids/get-list")
          .headers(setAuthorisation(roles = listOf("BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(listOf(NOMIS_BOOKING_ID)))
          .exchange()
          .expectStatus().isForbidden
      }
    }
  }
}
