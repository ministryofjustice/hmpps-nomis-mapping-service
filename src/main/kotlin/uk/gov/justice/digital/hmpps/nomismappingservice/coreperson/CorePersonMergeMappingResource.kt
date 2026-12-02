package uk.gov.justice.digital.hmpps.nomismappingservice.coreperson

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.validation.Valid
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.addresscontact.CorePersonAddressContactMappingsByNomisIdsRequest
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.addresscontact.CorePersonAddressContactService
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.aliasidentifier.CorePersonAliasIdentifierMappingsByNomisIdsRequest
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.aliasidentifier.CorePersonAliasIdentifierService
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse

@RestController
@Validated
@PreAuthorize("hasRole('NOMIS_MAPPING_API__SYNCHRONISATION__RW')")
@RequestMapping("/mapping/core-person/merge", produces = [MediaType.APPLICATION_JSON_VALUE])
class CorePersonMergeMappingResource(
  private val corePersonMergeService: CorePersonMergeService,
  private val corePersonAddressContactService: CorePersonAddressContactService,
  private val corePersonAliasIdentifierService: CorePersonAliasIdentifierService,
) {
  private companion object {
    private val log: Logger = LoggerFactory.getLogger(this::class.java)
  }

  @PostMapping
  @Operation(
    summary = "Replaces mappings for a merge",
    description = """Replaces address, contact, address usage, alias and identifier mappings for a merge with the provided mappings on the to person.
      The corresponding mappings of the from person will be deleted.
      Requires ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW""",
    responses = [
      ApiResponse(responseCode = "200", description = "Mappings replaced"),
      ApiResponse(
        responseCode = "400",
        description = "Invalid request, e.g. to and from prison numbers are the same or child mappings are not for the to person",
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
  suspend fun merge(
    @RequestBody @Valid
    mappings: CorePersonMergeMappingsDto,
  ) = corePersonMergeService.merge(mappings).also {
    log.info("Replaced mappings for merged to nomis prisoner number ${mappings.toNomisPrisonNumber} deleted mappings for the merged from nomis prisoner number ${mappings.fromNomisPrisonNumber}")
  }

  @PostMapping("/mappings/by-nomis-ids")
  @Operation(
    summary = "Get alias, identifier, address and contact mappings by nomis ids",
    description = """Retrieves mappings by nomis ids. 
    Used during a merge to find existing corresponding cpr ids. 
    These can then be passed these to the cpr service and allow cpr to maintain them.
    Maintaining cpr ids allows down stream services to continue to use them.
    Requires role ROLE_NOMIS_MAPPING_API__SYNCHRONISATION__RW""",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Mapping data",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Access this endpoint is forbidden",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  suspend fun getMappingsFromNomisIdsForMerge(
    @RequestBody mappingRequest: CorePersonMappingsByNomisIdsRequest,
  ): CorePersonMappingsResult {
    val aliasIdentifierMappings = corePersonAliasIdentifierService.getMappingResultFromNomisIds(
      CorePersonAliasIdentifierMappingsByNomisIdsRequest(
        aliases = mappingRequest.aliases,
        identifiers = mappingRequest.identifiers,
      ),
    )
    val addressContactMappings = corePersonAddressContactService.getMappingResultFromNomisIds(
      CorePersonAddressContactMappingsByNomisIdsRequest(
        addresses = mappingRequest.addresses,
        contacts = mappingRequest.contacts,
        addressUsages = mappingRequest.addressUsages,
      ),
    )
    return CorePersonMappingsResult(
      aliases = aliasIdentifierMappings.aliases,
      identifiers = aliasIdentifierMappings.identifiers,
      addresses = addressContactMappings.addresses,
      contacts = addressContactMappings.contacts,
      addressUsages = addressContactMappings.addressUsages,
    )
  }
}
