package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.migration

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.nomismappingservice.config.DuplicateMappingException
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse

@RestController
@Validated
@PreAuthorize("hasRole('NOMIS_MAPPING_API__SYNCHRONISATION__RW')")
@RequestMapping("/mapping/release-schedule", produces = [MediaType.APPLICATION_JSON_VALUE])
class ReleaseDetailsMigrationResource(
  private val service: ReleaseDetailsMigrationService,
) {

  @PutMapping("/migrate")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
    summary = "Replaces the release details mappings for a prisoner's bookings which are all migrated at the same time",
    description = "Deletes any existing release details mappings for the requested bookings and creates the new ones in one transaction. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    requestBody = io.swagger.v3.oas.annotations.parameters.RequestBody(
      content = [Content(mediaType = "application/json", schema = Schema(implementation = ReleaseDetailsMappingsDto::class))],
    ),
    responses = [
      ApiResponse(responseCode = "201", description = "Mappings created"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Access forbidden for this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "409",
        description = "A DPS ID is already mapped to a booking that is not in the request.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun createReleaseDetailsMigrationMappings(
    @RequestBody mappings: ReleaseDetailsMappingsDto,
  ) = try {
    service.createMigrationMappings(mappings)
  } catch (dke: DuplicateKeyException) {
    throw DuplicateMappingException(
      messageIn = "Release details mapping already exists",
      duplicate = mappings,
      cause = dke,
    )
  }

  @PostMapping("/nomis-booking-ids/get-list")
  @Operation(
    summary = "Retrieves the release details mappings for the supplied NOMIS booking ids",
    description = "Bookings without a mapping are omitted from the response. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    requestBody = io.swagger.v3.oas.annotations.parameters.RequestBody(
      content = [Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = Long::class)))],
    ),
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Mappings returned",
        content = [Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = ReleaseDetailsBookingMappingDto::class)))],
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Access forbidden for this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getReleaseDetailsMappingsByBookingIds(
    @RequestBody bookingIds: List<Long>,
  ): List<ReleaseDetailsBookingMappingDto> = service.getMappingsByBookingIds(bookingIds)
}
