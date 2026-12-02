package uk.gov.justice.digital.hmpps.nomismappingservice.coreperson

import jakarta.validation.ValidationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.addresscontact.CorePersonAddressContactService
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.aliasidentifier.CorePersonAliasIdentifierService

@Service
@Transactional(readOnly = true)
class CorePersonMergeService(
  private val corePersonAddressContactService: CorePersonAddressContactService,
  private val corePersonAliasIdentifierService: CorePersonAliasIdentifierService,
) {

  @Transactional
  suspend fun merge(mappings: CorePersonMergeMappingsDto) {
    validate(mappings)
    corePersonAddressContactService.merge(
      fromPrisonNumber = mappings.fromNomisPrisonNumber,
      toPrisonNumber = mappings.toNomisPrisonNumber,
      contacts = mappings.contacts,
      addresses = mappings.addresses,
      addressUsages = mappings.addressUsages,
    )
    corePersonAliasIdentifierService.merge(
      fromPrisonNumber = mappings.fromNomisPrisonNumber,
      toPrisonNumber = mappings.toNomisPrisonNumber,
      aliases = mappings.aliases,
      identifiers = mappings.identifiers,
    )
  }

  private fun validate(mappings: CorePersonMergeMappingsDto) {
    val to = mappings.toNomisPrisonNumber
    if (to == mappings.fromNomisPrisonNumber) {
      throw ValidationException("to nomis prison number: $to and from nomis prison number: ${mappings.fromNomisPrisonNumber} cannot be the same")
    }
    if (mappings.addresses.any { it.nomisPrisonNumber != to } ||
      mappings.contacts.any { it.nomisPrisonNumber != to } ||
      mappings.addressUsages.any { it.nomisPrisonNumber != to } ||
      mappings.aliases.any { it.nomisPrisonNumber != to } ||
      mappings.identifiers.any { it.nomisPrisonNumber != to }
    ) {
      throw ValidationException("Child mappings must have the same nomis prison number as the to nomis prison number: $to")
    }
  }
}
