package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.nomismappingservice.config.DuplicateMappingException
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse
import java.util.UUID

@RestController
@Validated
@PreAuthorize("hasRole('NOMIS_MAPPING_API__SYNCHRONISATION__RW')")
@RequestMapping("/mapping/release-schedule", produces = [MediaType.APPLICATION_JSON_VALUE])
class ReleaseDetailsMappingResource(
  private val service: ReleaseDetailsMappingService,
) {

  @GetMapping("/nomis-id/{nomisBookingId}")
  @Operation(
    summary = "Gets the release details mapping for a booking by NOMIS booking ID",
    description = "Gets the release details mapping for a booking by NOMIS booking ID. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(responseCode = "200", description = "Release details mapping returned"),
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
        responseCode = "404",
        description = "The mapping does not exist.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getReleaseDetailsMappingByNomisBookingId(
    @PathVariable nomisBookingId: Long,
  ) = service.getMappingByNomisBookingId(nomisBookingId)

  @GetMapping("/dps-id/{dpsId}")
  @Operation(
    summary = "Gets the release details mapping for a booking by DPS ID",
    description = "Gets the release details mapping for a booking by DPS release details ID. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(responseCode = "200", description = "Release details mapping returned"),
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
        responseCode = "404",
        description = "The mapping does not exist.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getReleaseDetailsMappingByDpsId(
    @PathVariable dpsId: UUID,
  ) = service.getMappingByDpsId(dpsId)

  @PutMapping
  @Operation(
    summary = "Creates a release details mapping, or replaces the existing mapping for the booking",
    description = "Creates or updates the release details mapping for a booking. If the booking is already mapped then the DPS ID and mapping type are replaced. If the DPS ID is already mapped to a different booking the request is rejected. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    requestBody = io.swagger.v3.oas.annotations.parameters.RequestBody(
      content = [Content(mediaType = "application/json", schema = Schema(implementation = ReleaseDetailsMappingDto::class))],
    ),
    responses = [
      ApiResponse(responseCode = "200", description = "Release details mapping upserted or exists"),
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
        description = "The DPS ID is already mapped to a different booking.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun upsertReleaseDetailsMapping(
    @RequestBody mapping: ReleaseDetailsMappingDto,
  ) = try {
    service.upsertMapping(mapping)
  } catch (dke: DuplicateKeyException) {
    throw DuplicateMappingException(
      messageIn = "Release details mapping already exists",
      duplicate = mapping,
      existing = service.getMappingByDpsIdOrNull(mapping.dpsId),
      cause = dke,
    )
  }
}
