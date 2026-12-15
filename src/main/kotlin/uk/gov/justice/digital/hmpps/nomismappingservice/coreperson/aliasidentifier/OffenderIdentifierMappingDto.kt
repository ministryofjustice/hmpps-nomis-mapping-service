package uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.aliasidentifier

import io.swagger.v3.oas.annotations.media.Schema
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.AbstractCorePersonMappingDto
import uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.CorePersonMappingType
import java.time.LocalDateTime

class OffenderIdentifierMappingDto(
  @Schema(description = "CPR id")
  val cprId: String,
  @Schema(description = "NOMIS offender id")
  val nomisOffenderId: Long,
  @Schema(description = "NOMIS identifier sequence")
  val nomisIdentifierSequence: Int,
  @Schema(description = "NOMIS prison number aka Offender number")
  val nomisPrisonNumber: String,
  label: String?,
  mappingType: CorePersonMappingType,
  whenCreated: LocalDateTime?,
) : AbstractCorePersonMappingDto(label = label, mappingType = mappingType, whenCreated = whenCreated)

@Schema(description = "An identifier that NOMIS has moved to a different offender id and sequence")
data class MovedOffenderIdentifierMappingDto(
  @Schema(description = "The NOMIS offender id the identifier was previously against", example = "1234567")
  val oldOffenderId: Long,
  @Schema(description = "The previous NOMIS identifier sequence", example = "1")
  val oldSequence: Int,
  @Schema(description = "The NOMIS offender id the identifier is now against", example = "7654321")
  val newOffenderId: Long,
  @Schema(description = "The new NOMIS identifier sequence", example = "3")
  val newSequence: Int,
)
