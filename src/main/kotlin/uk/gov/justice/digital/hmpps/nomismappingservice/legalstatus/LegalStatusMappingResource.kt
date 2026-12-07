package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.validation.Valid
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.nomismappingservice.config.DuplicateMappingErrorResponse
import uk.gov.justice.digital.hmpps.nomismappingservice.config.DuplicateMappingException
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse
import java.util.UUID

@RestController
@Validated
@PreAuthorize("hasRole('NOMIS_MAPPING_API__SYNCHRONISATION__RW')")
@RequestMapping("/mapping/legal-status", produces = [MediaType.APPLICATION_JSON_VALUE])
class LegalStatusMappingResource(private val service: LegalStatusMappingService) {

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
    summary = "Creates a new legal status mapping",
    description = "Creates a mapping between a NOMIS booking id and sequence number, and a DPS legal status id. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    requestBody = io.swagger.v3.oas.annotations.parameters.RequestBody(
      content = [Content(mediaType = "application/json", schema = Schema(implementation = ImprisonmentStatusMappingDto::class))],
    ),
    responses = [
      ApiResponse(responseCode = "201", description = "Mapping created"),
      ApiResponse(
        responseCode = "400",
        description = "Invalid request",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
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
      ApiResponse(
        responseCode = "409",
        description = "Indicates a duplicate mapping has been rejected. If Error code = 1409 the body will return a DuplicateErrorResponse",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = DuplicateMappingErrorResponse::class))],
      ),
    ],
  )
  suspend fun createLegalStatusMapping(
    @RequestBody @Valid
    mapping: ImprisonmentStatusMappingDto,
  ) = try {
    service.createMapping(mapping)
  } catch (e: DuplicateKeyException) {
    throw DuplicateMappingException(
      messageIn = "Legal status mapping already exists",
      duplicate = mapping,
      existing = service.findExistingMappingSimilarTo(mapping),
      cause = e,
    )
  }

  @PostMapping("/batch")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
    summary = "Creates a batch of new legal status mappings",
    description = "Creates mappings between a batch of NOMIS booking ids and sequence numbers, and DPS legal status ids. No mappings are created if any are rejected. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    requestBody = io.swagger.v3.oas.annotations.parameters.RequestBody(
      content = [Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = ImprisonmentStatusMappingDto::class)))],
    ),
    responses = [
      ApiResponse(responseCode = "201", description = "Mappings created"),
      ApiResponse(
        responseCode = "400",
        description = "Invalid request",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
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
      ApiResponse(
        responseCode = "409",
        description = "Indicates a duplicate mapping has been rejected. If Error code = 1409 the body will return a DuplicateErrorResponse",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = DuplicateMappingErrorResponse::class))],
      ),
    ],
  )
  suspend fun createLegalStatusMappings(
    @RequestBody @Valid
    mappings: List<@Valid ImprisonmentStatusMappingDto>,
  ) = try {
    service.createMappings(mappings)
  } catch (e: DuplicateKeyException) {
    val (duplicate, existing) = findDuplicateInStoredMappings(mappings) ?: throw e
    throw DuplicateMappingException(
      messageIn = "Legal status mapping already exists",
      duplicate = duplicate,
      existing = existing,
      cause = e,
    )
  }

  @GetMapping("/nomis-booking-id/{bookingId}/nomis-sequence/{sequence}")
  @Operation(
    summary = "Gets a legal status mapping by NOMIS id",
    description = "Retrieves the mapping for a NOMIS booking id and sequence number. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Mapping returned",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ImprisonmentStatusMappingDto::class))],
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
      ApiResponse(
        responseCode = "404",
        description = "The mapping does not exist",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getLegalStatusMappingByNomisId(
    @Schema(description = "NOMIS booking id", example = "12345", required = true)
    @PathVariable
    bookingId: Long,
    @Schema(description = "NOMIS sequence number within the booking", example = "1", required = true)
    @PathVariable
    sequence: Int,
  ): ImprisonmentStatusMappingDto = service.getMappingByNomisId(bookingId, sequence)

  @DeleteMapping("/nomis-booking-id/{bookingId}/nomis-sequence/{sequence}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
    summary = "Deletes a legal status mapping by NOMIS id",
    description = "Deletes the mapping for a NOMIS booking id and sequence number. Succeeds if the mapping does not exist. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(responseCode = "204", description = "Mapping deleted"),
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
  suspend fun deleteLegalStatusMappingByNomisId(
    @Schema(description = "NOMIS booking id", example = "12345", required = true)
    @PathVariable
    bookingId: Long,
    @Schema(description = "NOMIS sequence number within the booking", example = "1", required = true)
    @PathVariable
    sequence: Int,
  ) = service.deleteMappingByNomisId(bookingId, sequence)

  @GetMapping("/dps-id/{dpsId}")
  @Operation(
    summary = "Gets a legal status mapping by DPS id",
    description = "Retrieves the mapping for a DPS legal status id. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Mapping returned",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ImprisonmentStatusMappingDto::class))],
      ),
      ApiResponse(
        responseCode = "400",
        description = "Invalid DPS id",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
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
      ApiResponse(
        responseCode = "404",
        description = "The mapping does not exist",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getLegalStatusMappingByDpsId(
    @Schema(description = "DPS legal status id", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", required = true)
    @PathVariable
    dpsId: UUID,
  ): ImprisonmentStatusMappingDto = service.getMappingByDpsId(dpsId)

  @DeleteMapping("/dps-id/{dpsId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
    summary = "Deletes a legal status mapping by DPS id",
    description = "Deletes the mapping for a DPS legal status id. Succeeds if the mapping does not exist. Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW",
    responses = [
      ApiResponse(responseCode = "204", description = "Mapping deleted"),
      ApiResponse(
        responseCode = "400",
        description = "Invalid DPS id",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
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
  suspend fun deleteLegalStatusMappingByDpsId(
    @Schema(description = "DPS legal status id", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", required = true)
    @PathVariable
    dpsId: UUID,
  ) = service.deleteMappingByDpsId(dpsId)

  private suspend fun findDuplicateInStoredMappings(mappings: List<ImprisonmentStatusMappingDto>): Pair<ImprisonmentStatusMappingDto, ImprisonmentStatusMappingDto>? {
    mappings.forEach { mapping ->
      service.findExistingMappingSimilarTo(mapping)?.let { return mapping to it }
    }
    return null
  }
}
