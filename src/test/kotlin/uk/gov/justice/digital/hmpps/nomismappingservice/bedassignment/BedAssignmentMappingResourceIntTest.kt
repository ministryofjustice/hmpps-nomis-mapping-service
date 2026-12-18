package uk.gov.justice.digital.hmpps.nomismappingservice.bedassignment

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.ParameterizedTypeReference
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.expectBody
import org.springframework.web.reactive.function.BodyInserters
import uk.gov.justice.digital.hmpps.nomismappingservice.helper.TestDuplicateErrorResponse
import uk.gov.justice.digital.hmpps.nomismappingservice.integration.IntegrationTestBase
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

private const val DPS_BED_ASSIGNMENT_ID = "e52d7268-6e10-41a8-a0b9-2319b32520d6"
private const val DPS_BED_ASSIGNMENT_ID2 = "edcd118c-41ba-42ea-b5c4-404b453ad58b"
private const val OFFENDER_NO = "A1234AA"
private const val BOOKING_ID = 12345L

class BedAssignmentMappingResourceIntTest : IntegrationTestBase() {
  @Autowired
  private lateinit var repository: BedAssignmentMappingRepository

  private fun generateUUIDs(n: Long) = "de91dfa7-821f-4552-a427-000000${n.toString().padStart(6, '0')}"
  private fun generateUUID(n: Long) = UUID.fromString(generateUUIDs(n))

  private fun postCreateMappingRequest(
    nomisBookingId: Long = BOOKING_ID,
    sequence: Int = 1,
    dpsBedAssignmentId: String = DPS_BED_ASSIGNMENT_ID,
    label: String = "2022-01-01",
    mappingType: BedAssignmentMappingType = BedAssignmentMappingType.DPS_CREATED,
  ) {
    webTestClient.post().uri("/mapping/bed-assignments")
      .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
      .contentType(MediaType.APPLICATION_JSON)
      .body(
        BodyInserters.fromValue(
          BedAssignmentMappingDto(
            nomisBookingId = nomisBookingId,
            nomisSequence = sequence,
            dpsBedAssignmentId = dpsBedAssignmentId,
            label = label,
            mappingType = mappingType,
          ),
        ),
      )
      .exchange()
      .expectStatus().isCreated
  }

  private fun deleteData() = runBlocking {
    repository.deleteAll()
  }

  @Nested
  @DisplayName("POST /mapping/bed-assignments")
  inner class CreateMapping {
    private lateinit var existingMapping: BedAssignmentMapping
    private val mapping = BedAssignmentMappingDto(
      dpsBedAssignmentId = DPS_BED_ASSIGNMENT_ID,
      nomisBookingId = BOOKING_ID,
      nomisSequence = 1,
      label = "2024-02-01T12:45:12",
      mappingType = BedAssignmentMappingType.MIGRATED,
    )

    @BeforeEach
    fun setUp() = runTest {
      existingMapping = repository.save(
        BedAssignmentMapping(
          dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID2),
          nomisBookingId = 3456L,
          nomisSequence = 1,
          label = "2024-01-01T12:45:12",
          mappingType = BedAssignmentMappingType.DPS_CREATED,
        ),
      )
    }

    @AfterEach
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mapping))
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mapping))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mapping))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `returns 201 when mapping created`() = runTest {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mapping))
          .exchange()
          .expectStatus().isCreated

        val createdMapping = repository.findById(UUID.fromString(mapping.dpsBedAssignmentId))!!

        assertThat(createdMapping.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
        assertThat(createdMapping.nomisBookingId).isEqualTo(BOOKING_ID)
        assertThat(createdMapping.nomisSequence).isEqualTo(1)
        assertThat(createdMapping.dpsBedAssignmentId.toString()).isEqualTo(mapping.dpsBedAssignmentId)
        assertThat(createdMapping.mappingType).isEqualTo(mapping.mappingType)
        assertThat(createdMapping.label).isEqualTo(mapping.label)
      }

      @Test
      fun `can create with minimal data`() = runTest {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                {
                  "nomisBookingId": $BOOKING_ID,
                  "nomisSequence": 2,
                  "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID"
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isCreated

        val createdMapping = repository.findById(UUID.fromString(DPS_BED_ASSIGNMENT_ID))!!

        assertThat(createdMapping.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
        assertThat(createdMapping.nomisBookingId).isEqualTo(BOOKING_ID)
        assertThat(createdMapping.nomisSequence).isEqualTo(2)
        assertThat(createdMapping.dpsBedAssignmentId).isEqualTo(UUID.fromString(DPS_BED_ASSIGNMENT_ID))
        assertThat(createdMapping.mappingType).isEqualTo(BedAssignmentMappingType.DPS_CREATED)
        assertThat(createdMapping.label).isNull()
      }

      @Test
      fun `can post and then get mapping`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                {
                  "nomisBookingId": 54555,
                  "nomisSequence": 1,
                  "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID"
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isCreated

        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/54555/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk

        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/$DPS_BED_ASSIGNMENT_ID")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `returns 400 when mapping type is invalid`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                {
                  "nomisBookingId": $BOOKING_ID,
                  "nomisSequence": 1,
                  "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID",
                  "mappingType": "INVALID_TYPE"
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `returns 400 when DPS id is missing`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              //language=JSON
              """
                {
                  "nomisBookingId": $BOOKING_ID,
                  "nomisSequence": 1,
                  
                  "mappingType": "MIGRATED"
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `returns 400 when NOMIS id is missing`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                {
                  "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID",
                  "mappingType": "MIGRATED"
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `returns 409 if nomis ids already exist`() {
        val dpsBedAssignmentId = UUID.randomUUID().toString()
        val duplicateResponse = webTestClient.post()
          .uri("/mapping/bed-assignments")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              BedAssignmentMappingDto(
                nomisBookingId = existingMapping.nomisBookingId,
                nomisSequence = existingMapping.nomisSequence,
                dpsBedAssignmentId = dpsBedAssignmentId,
              ),
            ),
          )
          .exchange()
          .expectStatus().isEqualTo(409)
          .expectBody(
            object :
              ParameterizedTypeReference<TestDuplicateErrorResponse>() {},
          )
          .returnResult().responseBody

        with(duplicateResponse!!) {
          // since this is an untyped map an int will be assumed for such small numbers
          assertThat(this.moreInfo.existing)
            .containsEntry("nomisBookingId", existingMapping.nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", existingMapping.dpsBedAssignmentId.toString())
          assertThat(this.moreInfo.duplicate)
            .containsEntry("nomisBookingId", existingMapping.nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", dpsBedAssignmentId)
        }
      }
    }
  }

  @Nested
  @DisplayName("POST /mapping/bed-assignments/{offenderNo}/all")
  inner class CreateMappingsForPrisoner {
    @AfterEach
    fun cleanUp() = deleteData()

    private var existingMapping: BedAssignmentMapping = BedAssignmentMapping(
      dpsBedAssignmentId = generateUUID(1),
      nomisBookingId = 50001L,
      nomisSequence = 1,
      label = "2023-01-01T12:45:12",
      mappingType = BedAssignmentMappingType.MIGRATED,
    )
    private val mappings = PrisonerBedAssignmentMappingsDto(
      mappings = listOf(
        BedAssignmentMappingIdDto(
          dpsBedAssignmentId = "e52d7268-6e10-41a8-a0b9-000000000002",
          nomisBookingId = 50002L,
          nomisSequence = 1,
        ),
        BedAssignmentMappingIdDto(
          dpsBedAssignmentId = "fd4e55a8-0805-439b-9e27-000000000003",
          nomisBookingId = 50003L,
          nomisSequence = 1,
        ),
      ),
    )

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/A1111AA/all")
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/A1111AA/all")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/A1111AA/all")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `returns 201 when mappings created`() = runTest {
        webTestClient.post()
          .uri("/mapping/bed-assignments/$OFFENDER_NO/all")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isCreated

        with(mappings) {
          repository.findById(UUID.fromString(mappings[0].dpsBedAssignmentId))!!.let {
            assertThat(it.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
            assertThat(it.nomisBookingId).isEqualTo(mappings[0].nomisBookingId)
            assertThat(it.nomisSequence).isEqualTo(mappings[0].nomisSequence)
            assertThat(it.dpsBedAssignmentId.toString()).isEqualTo(mappings[0].dpsBedAssignmentId)
            assertThat(it.mappingType).isEqualTo(mappingType)
            assertThat(it.label).isEqualTo(label)
          }

          repository.findById(UUID.fromString(mappings[1].dpsBedAssignmentId))!!.let {
            assertThat(it.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
            assertThat(it.nomisBookingId).isEqualTo(mappings[1].nomisBookingId)
            assertThat(it.nomisSequence).isEqualTo(mappings[1].nomisSequence)
            assertThat(it.dpsBedAssignmentId.toString()).isEqualTo(mappings[1].dpsBedAssignmentId)
            assertThat(it.mappingType).isEqualTo(mappingType)
            assertThat(it.label).isEqualTo(label)
          }
        }
      }

      @Test
      fun `replaces earlier mappings for the same bookings when a prisoner is migrated again`() = runTest {
        val earlierForSameBooking = repository.save(existingMapping.copy(nomisBookingId = 50002L, nomisSequence = 2))
        val otherBooking = repository.save(existingMapping.copy(dpsBedAssignmentId = generateUUID(9)))

        webTestClient.post()
          .uri("/mapping/bed-assignments/$OFFENDER_NO/all")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isCreated

        assertThat(repository.findById(earlierForSameBooking.dpsBedAssignmentId)).isNull()
        assertThat(repository.findById(otherBooking.dpsBedAssignmentId)).isNotNull
        assertThat(repository.findById(UUID.fromString(mappings.mappings[0].dpsBedAssignmentId))).isNotNull
        assertThat(repository.findById(UUID.fromString(mappings.mappings[1].dpsBedAssignmentId))).isNotNull
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `returns 400 when mapping type is invalid`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/$OFFENDER_NO/all")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                {
                "mappingType": "INVALID_TYPE",
                "mappings": [
                    {
                      "nomisBookingId": $BOOKING_ID,
                      "nomisSequence": 54321,
                      "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID"
                    }
                  ]
                }
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `will return 409 if the dps id is already mapped to another booking`() = runTest {
        existingMapping = repository.save(existingMapping)

        val nomisBookingId = 50009L
        val duplicateResponse = webTestClient.post()
          .uri("/mapping/bed-assignments/$OFFENDER_NO/all")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              PrisonerBedAssignmentMappingsDto(
                mappings = mappings.mappings + BedAssignmentMappingIdDto(
                  dpsBedAssignmentId = existingMapping.dpsBedAssignmentId.toString(),
                  nomisBookingId = nomisBookingId,
                  nomisSequence = existingMapping.nomisSequence,
                ),
              ),
            ),
          )
          .exchange()
          .expectStatus().isEqualTo(409)
          .expectBody(
            object :
              ParameterizedTypeReference<TestDuplicateErrorResponse>() {},
          )
          .returnResult().responseBody

        with(duplicateResponse!!) {
          // since this is an untyped map an int will be assumed for such small numbers
          assertThat(this.moreInfo.existing)
            .containsEntry("nomisBookingId", existingMapping.nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", existingMapping.dpsBedAssignmentId.toString())
          assertThat(this.moreInfo.duplicate)
            .containsEntry("nomisBookingId", nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", existingMapping.dpsBedAssignmentId.toString())
        }
      }
    }
  }

  @Nested
  @DisplayName("POST /mapping/bed-assignments/batch")
  inner class CreateMappings {
    private var existingMapping: BedAssignmentMapping = BedAssignmentMapping(
      dpsBedAssignmentId = generateUUID(1),
      nomisBookingId = 50001L,
      nomisSequence = 1,
      label = "2023-01-01T12:45:12",
      mappingType = BedAssignmentMappingType.MIGRATED,
    )
    private val mappings = listOf(
      BedAssignmentMappingDto(
        dpsBedAssignmentId = "e52d7268-6e10-41a8-a0b9-000000000002",
        nomisBookingId = 50002L,
        nomisSequence = 1,
        mappingType = BedAssignmentMappingType.DPS_CREATED,
      ),
      BedAssignmentMappingDto(
        dpsBedAssignmentId = "fd4e55a8-0805-439b-9e27-000000000003",
        nomisBookingId = 50003L,
        nomisSequence = 1,
        mappingType = BedAssignmentMappingType.NOMIS_CREATED,
      ),
    )

    @BeforeEach
    fun setUp() = runTest {
      existingMapping = repository.save(existingMapping)
    }

    @AfterEach
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .headers(setAuthorisation(roles = listOf()))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `returns 201 when mappings created`() = runTest {
        webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue(mappings))
          .exchange()
          .expectStatus().isCreated

        val createdMapping1 = repository.findById(UUID.fromString(mappings[0].dpsBedAssignmentId))!!

        assertThat(createdMapping1.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
        assertThat(createdMapping1.nomisBookingId).isEqualTo(mappings[0].nomisBookingId)
        assertThat(createdMapping1.nomisSequence).isEqualTo(mappings[0].nomisSequence)
        assertThat(createdMapping1.dpsBedAssignmentId.toString()).isEqualTo(mappings[0].dpsBedAssignmentId)
        assertThat(createdMapping1.mappingType).isEqualTo(mappings[0].mappingType)
        assertThat(createdMapping1.label).isEqualTo(mappings[0].label)

        val createdMapping2 = repository.findById(UUID.fromString(mappings[1].dpsBedAssignmentId))!!

        assertThat(createdMapping2.whenCreated).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
        assertThat(createdMapping2.nomisBookingId).isEqualTo(mappings[1].nomisBookingId)
        assertThat(createdMapping2.nomisSequence).isEqualTo(mappings[1].nomisSequence)
        assertThat(createdMapping2.dpsBedAssignmentId.toString()).isEqualTo(mappings[1].dpsBedAssignmentId)
        assertThat(createdMapping2.mappingType).isEqualTo(mappings[1].mappingType)
        assertThat(createdMapping2.label).isEqualTo(mappings[1].label)
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `returns 400 when mapping type is invalid`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              """
                [
                    {
                      "nomisBookingId": $BOOKING_ID,
                    
                      "nomisSequence": 54321,
                      "dpsBedAssignmentId": "$DPS_BED_ASSIGNMENT_ID",
                      "mappingType": "INVALID_TYPE"
                    }
                  ]
              """.trimIndent(),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `will return 409 if nomis ids already exist`() {
        val dpsBedAssignmentId = UUID.randomUUID().toString()
        val duplicateResponse = webTestClient.post()
          .uri("/mapping/bed-assignments/batch")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .body(
            BodyInserters.fromValue(
              mappings + existingMapping.copy(dpsBedAssignmentId = UUID.fromString(dpsBedAssignmentId)),
            ),
          )
          .exchange()
          .expectStatus().isEqualTo(409)
          .expectBody(
            object :
              ParameterizedTypeReference<TestDuplicateErrorResponse>() {},
          )
          .returnResult().responseBody

        with(duplicateResponse!!) {
          // since this is an untyped map an int will be assumed for such small numbers
          assertThat(this.moreInfo.existing)
            .containsEntry("nomisBookingId", existingMapping.nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", existingMapping.dpsBedAssignmentId.toString())
          assertThat(this.moreInfo.duplicate)
            .containsEntry("nomisBookingId", existingMapping.nomisBookingId.toInt())
            .containsEntry("nomisSequence", existingMapping.nomisSequence)
            .containsEntry("dpsBedAssignmentId", dpsBedAssignmentId)
        }
      }
    }
  }

  @Nested
  @DisplayName("GET /mapping/bed-assignments/booking-id/{bookingId}/sequence/{sequence}")
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  inner class GetMappingByNomisId {
    lateinit var mapping: BedAssignmentMapping

    @BeforeAll
    fun setUp() = runTest {
      mapping = repository.save(
        BedAssignmentMapping(
          dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID2),
          nomisBookingId = BOOKING_ID,
          nomisSequence = 1,
          label = "2023-01-01T12:45:12",
          mappingType = BedAssignmentMappingType.MIGRATED,
        ),
      )
    }

    @AfterAll
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `will return 404 when mapping does not exist`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNotFound
      }

      @Test
      fun `will return 200 when mapping does exist`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/$BOOKING_ID/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk
          .expectBody()
          .jsonPath("nomisBookingId").isEqualTo(mapping.nomisBookingId)
          .jsonPath("nomisSequence").isEqualTo(mapping.nomisSequence)
          .jsonPath("dpsBedAssignmentId").isEqualTo(mapping.dpsBedAssignmentId.toString())
          .jsonPath("mappingType").isEqualTo(mapping.mappingType.name)
          .jsonPath("label").isEqualTo(mapping.label!!)
          .jsonPath("whenCreated").value<String> {
            assertThat(LocalDateTime.parse(it)).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
          }
      }
    }
  }

  @Nested
  @DisplayName("POST /mapping/bed-assignments/booking-ids")
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  inner class GetMappingsByBookingIds {
    @BeforeAll
    fun setUp() = runTest {
      listOf(1L to 1, 1L to 2, 2L to 1, 3L to 1).forEachIndexed { i, (booking, sequence) ->
        repository.save(
          BedAssignmentMapping(
            dpsBedAssignmentId = generateUUID(i.toLong()),
            nomisBookingId = booking,
            nomisSequence = sequence,
            label = "2023-01-01T12:45:12",
            mappingType = BedAssignmentMappingType.MIGRATED,
          ),
        )
      }
    }

    @AfterAll
    fun tearDown() = deleteData()

    private fun postBookingIds(bookingIds: List<Long>, roles: List<String>? = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")) = webTestClient.post()
      .uri("/mapping/bed-assignments/booking-ids")
      .apply { roles?.let { headers(setAuthorisation(roles = it)) } }
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(bookingIds)
      .exchange()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        postBookingIds(listOf(1L), roles = null)
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        postBookingIds(listOf(1L), roles = listOf())
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        postBookingIds(listOf(1L), roles = listOf("ROLE_BANANAS"))
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `will return 400 when body is not a list of booking ids`() {
        webTestClient.post()
          .uri("/mapping/bed-assignments/booking-ids")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue("""["abc"]""")
          .exchange()
          .expectStatus().isBadRequest
      }

      @Test
      fun `will return 400 when no booking ids supplied`() {
        postBookingIds(listOf())
          .expectStatus().isBadRequest
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `will ignore bookings with no mappings`() {
        postBookingIds(listOf(2L, 999L))
          .expectStatus().isOk
          .expectBody()
          .jsonPath("$.length()").isEqualTo(1)
          .jsonPath("$[0].nomisBookingId").isEqualTo(2)
      }

      @Test
      fun `will return all mappings for the given bookings`() {
        postBookingIds(listOf(1L, 3L))
          .expectStatus().isOk
          .expectBody()
          .jsonPath("$.length()").isEqualTo(3)
          .jsonPath("$[0].nomisBookingId").isEqualTo(1)
          .jsonPath("$[0].nomisSequence").isEqualTo(1)
          .jsonPath("$[1].nomisBookingId").isEqualTo(1)
          .jsonPath("$[1].nomisSequence").isEqualTo(2)
          .jsonPath("$[2].nomisBookingId").isEqualTo(3)
          .jsonPath("$[2].nomisSequence").isEqualTo(1)
      }
    }
  }

  @Nested
  @DisplayName("GET /mapping/bed-assignments/dps-bed-assignment-id/{dpsBedAssignmentId}")
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  inner class GetMappingsByDpsId {
    lateinit var mapping1: BedAssignmentMapping
    lateinit var mapping2: BedAssignmentMapping

    @BeforeAll
    fun setUp() {
      runTest {
        mapping1 = repository.save(
          BedAssignmentMapping(
            dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID),
            nomisBookingId = BOOKING_ID,
            nomisSequence = 1,
            label = "2023-01-01T12:45:12",
            mappingType = BedAssignmentMappingType.MIGRATED,
          ),
        )
        mapping2 = repository.save(
          BedAssignmentMapping(
            dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID2),
            nomisSequence = 2,
            nomisBookingId = BOOKING_ID,
            label = "2023-06-01T12:45:12",
            mappingType = BedAssignmentMappingType.DPS_CREATED,
          ),
        )
      }
    }

    @AfterAll
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping1.dpsBedAssignmentId}")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping1.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping1.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `will return 404 when mapping does not exist`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/00001111-0000-0000-0000-000011112222")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNotFound
      }

      @Test
      fun `will return 200 when mapping does exist`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping1.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk
          .expectBody()
          .jsonPath("dpsBedAssignmentId").isEqualTo(mapping1.dpsBedAssignmentId.toString())
          .jsonPath("nomisBookingId").isEqualTo(mapping1.nomisBookingId)
          .jsonPath("nomisSequence").isEqualTo(mapping1.nomisSequence)
          .jsonPath("mappingType").isEqualTo(mapping1.mappingType.name)
          .jsonPath("label").isEqualTo(mapping1.label!!)
          .jsonPath("whenCreated").value<String> {
            assertThat(LocalDateTime.parse(it)).isCloseTo(LocalDateTime.now(), within(10, ChronoUnit.SECONDS))
          }
      }
    }
  }

  @DisplayName("GET /mapping/bed-assignments/migration-id/{migrationId}/count-by-prisoner")
  @Nested
  inner class GetMappingCountByMigrationIdTest {
    @AfterEach
    fun cleanUp() = deleteData()

    @Test
    fun `access forbidden when no authority`() {
      webTestClient.get().uri("/mapping/bed-assignments/migration-id/2022-01-01T00:00:00/count-by-prisoner")
        .exchange()
        .expectStatus().isUnauthorized
    }

    @Test
    fun `access forbidden when no role`() {
      webTestClient.get().uri("/mapping/bed-assignments/migration-id/2022-01-01T00:00:00/count-by-prisoner")
        .headers(setAuthorisation(roles = listOf()))
        .exchange()
        .expectStatus().isForbidden
    }

    @Test
    fun `get bed assignment mappings by migration id forbidden with wrong role`() {
      webTestClient.get().uri("/mapping/bed-assignments/migration-id/2022-01-01T00:00:00/count-by-prisoner")
        .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
        .exchange()
        .expectStatus().isForbidden
    }

    @Test
    fun `get bed assignment mapping count success`() {
      (1L..5L).forEach {
        postCreateMappingRequest(
          it,
          1,
          generateUUIDs(it),
          label = "2022-01-01",
          mappingType = BedAssignmentMappingType.MIGRATED,
        )
      }

      webTestClient.get().uri("/mapping/bed-assignments/migration-id/2022-01-01/count-by-prisoner")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$").isEqualTo(2) // i.e. 5 rows divided by average-per-prisoner
    }

    @Test
    @Disabled
    fun `can request a different page size`() {
      (1L..6L).forEach {
        postCreateMappingRequest(
          it,
          1,
          generateUUIDs(it),
          label = "2022-01-01",
          mappingType = BedAssignmentMappingType.MIGRATED,
        )
      }
      webTestClient.get().uri {
        it.path("/mapping/bed-assignments/migration-id/2022-01-01/count-by-prisoner")
          .queryParam("size", "2")
          .queryParam("sort", "nomisSequence,asc")
          .build()
      }
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("totalElements").isEqualTo(6)
        .jsonPath("numberOfElements").isEqualTo(2)
        .jsonPath("number").isEqualTo(0)
        .jsonPath("totalPages").isEqualTo(3)
        .jsonPath("size").isEqualTo(2)
    }

    @Test
    @Disabled
    fun `can request a different page`() {
      (1L..3L).forEach {
        postCreateMappingRequest(it, 1, generateUUIDs(it), label = "2022-01-01", mappingType = BedAssignmentMappingType.MIGRATED)
      }
      webTestClient.get().uri {
        it.path("/mapping/bed-assignments/migration-id/2022-01-01/count-by-prisoner")
          .queryParam("size", "2")
          .queryParam("page", "1")
          .queryParam("sort", "nomisSequence,asc")
          .build()
      }
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("totalElements").isEqualTo(3)
        .jsonPath("numberOfElements").isEqualTo(1)
        .jsonPath("number").isEqualTo(1)
        .jsonPath("totalPages").isEqualTo(2)
        .jsonPath("size").isEqualTo(2)
    }
  }

  @DisplayName("GET /mapping/bed-assignments/migrated/latest")
  @Nested
  inner class GeMappingMigratedLatestTest {
    @AfterEach
    fun cleanUp() = deleteData()

    @Test
    fun `access forbidden when no authority`() {
      webTestClient.get().uri("/mapping/bed-assignments/migrated/latest")
        .exchange()
        .expectStatus().isUnauthorized
    }

    @Test
    fun `access forbidden when no role`() {
      webTestClient.get().uri("/mapping/bed-assignments/migrated/latest")
        .headers(setAuthorisation(roles = listOf()))
        .exchange()
        .expectStatus().isForbidden
    }

    @Test
    fun `access forbidden with wrong role`() {
      webTestClient.get().uri("/mapping/bed-assignments/migrated/latest")
        .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
        .exchange()
        .expectStatus().isForbidden
    }

    @Test
    fun `get retrieves latest migrated mapping`() {
      webTestClient.post().uri("/mapping/bed-assignments")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            BedAssignmentMappingDto(
              nomisSequence = 10,
              dpsBedAssignmentId = generateUUIDs(10),
              nomisBookingId = 10,
              label = "2022-01-01T00:00:00",
              mappingType = BedAssignmentMappingType.MIGRATED,
            ),
          ),
        )
        .exchange()
        .expectStatus().isCreated

      webTestClient.post().uri("/mapping/bed-assignments")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            BedAssignmentMappingDto(
              nomisSequence = 20,
              dpsBedAssignmentId = generateUUIDs(20),
              nomisBookingId = BOOKING_ID,
              label = "2022-01-02T00:00:00",
              mappingType = BedAssignmentMappingType.MIGRATED,
            ),
          ),
        )
        .exchange()
        .expectStatus().isCreated

      webTestClient.post().uri("/mapping/bed-assignments")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            BedAssignmentMappingDto(
              nomisSequence = 1,
              dpsBedAssignmentId = generateUUIDs(1),
              nomisBookingId = 2,
              label = "2022-01-02T10:00:00",
              mappingType = BedAssignmentMappingType.MIGRATED,
            ),
          ),
        )
        .exchange()
        .expectStatus().isCreated

      webTestClient.post().uri("/mapping/bed-assignments")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            BedAssignmentMappingDto(
              nomisSequence = 99,
              dpsBedAssignmentId = generateUUIDs(199),
              nomisBookingId = BOOKING_ID,
              label = "whatever",
              mappingType = BedAssignmentMappingType.DPS_CREATED,
            ),
          ),
        )
        .exchange()
        .expectStatus().isCreated

      val mapping = webTestClient.get().uri("/mapping/bed-assignments/migrated/latest")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .exchange()
        .expectStatus().isOk
        .expectBody<BedAssignmentMappingDto>()
        .returnResult().responseBody!!

      assertThat(mapping.nomisSequence).isEqualTo(1)
      assertThat(mapping.dpsBedAssignmentId).isEqualTo(generateUUIDs(1))
      assertThat(mapping.nomisBookingId).isEqualTo(2)
      assertThat(mapping.label).isEqualTo("2022-01-02T10:00:00")
      assertThat(mapping.mappingType).isEqualTo(BedAssignmentMappingType.MIGRATED)
      assertThat(mapping.whenCreated)
        .isCloseTo(LocalDateTime.now(), Assertions.byLessThan(5, ChronoUnit.SECONDS))
    }

    @Test
    fun `404 when no migrated mapping found`() {
      webTestClient.post().uri("/mapping/bed-assignments")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            BedAssignmentMappingDto(
              nomisSequence = 77,
              dpsBedAssignmentId = generateUUIDs(77),
              nomisBookingId = BOOKING_ID,
              label = "whatever",
              mappingType = BedAssignmentMappingType.DPS_CREATED,
            ),
          ),
        )
        .exchange()
        .expectStatus().isCreated

      val error = webTestClient.get().uri("/mapping/bed-assignments/migrated/latest")
        .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
        .exchange()
        .expectStatus().isNotFound
        .expectBody<ErrorResponse>()
        .returnResult().responseBody!!

      assertThat(error.userMessage).isEqualTo("Not Found: No migrated mapping found")
    }
  }

  @Nested
  @DisplayName("DELETE /mapping/bed-assignments/booking-id/{bookingId}/sequence/{sequence}")
  inner class DeleteMappingByNomisId {
    lateinit var mapping: BedAssignmentMapping

    @BeforeEach
    fun setUp() = runTest {
      mapping = repository.save(
        BedAssignmentMapping(
          dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID2),
          nomisBookingId = BOOKING_ID,
          nomisSequence = 1,
          label = "2023-01-01T12:45:12",
          mappingType = BedAssignmentMappingType.MIGRATED,
        ),
      )
    }

    @AfterEach
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `will return 204 even when mapping does not exist`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/booking-id/999/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNoContent
      }

      @Test
      fun `will return 204 when mapping does exist and is deleted`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/$BOOKING_ID/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk

        webTestClient.delete()
          .uri("/mapping/bed-assignments/booking-id/$BOOKING_ID/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNoContent

        webTestClient.get()
          .uri("/mapping/bed-assignments/booking-id/$BOOKING_ID/sequence/1")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNotFound
      }
    }
  }

  @Nested
  @DisplayName("DELETE /mapping/bed-assignments/dps-bed-assignment-id/{dpsBedAssignmentId}")
  inner class DeleteMappingByDpsId {
    lateinit var mapping: BedAssignmentMapping

    @BeforeEach
    fun setUp() = runTest {
      mapping = repository.save(
        BedAssignmentMapping(
          dpsBedAssignmentId = UUID.fromString(DPS_BED_ASSIGNMENT_ID2),
          nomisBookingId = BOOKING_ID,
          nomisSequence = 1,
          label = "2023-01-01T12:45:12",
          mappingType = BedAssignmentMappingType.MIGRATED,
        ),
      )
    }

    @AfterEach
    fun cleanUp() = deleteData()

    @Nested
    inner class Security {
      @Test
      fun `access not authorised when no authority`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .exchange()
          .expectStatus().isUnauthorized
      }

      @Test
      fun `access forbidden when no role`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf()))
          .exchange()
          .expectStatus().isForbidden
      }

      @Test
      fun `access forbidden with wrong role`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_BANANAS")))
          .exchange()
          .expectStatus().isForbidden
      }
    }

    @Nested
    inner class HappyPath {
      @Test
      fun `will return 204 even when mapping does not exist`() {
        webTestClient.delete()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/00001111-0000-0000-0000-000011112222")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNoContent
      }

      @Test
      fun `will return 204 when mapping does exist and is deleted`() {
        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isOk

        webTestClient.delete()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNoContent

        webTestClient.get()
          .uri("/mapping/bed-assignments/dps-bed-assignment-id/${mapping.dpsBedAssignmentId}")
          .headers(setAuthorisation(roles = listOf("ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW")))
          .exchange()
          .expectStatus().isNotFound
      }
    }
  }
}
