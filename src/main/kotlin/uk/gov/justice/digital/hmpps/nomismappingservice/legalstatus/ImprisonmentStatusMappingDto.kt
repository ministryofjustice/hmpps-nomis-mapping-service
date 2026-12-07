package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Size
import java.time.LocalDateTime
import java.util.UUID

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Imprisonment status mapping")
data class ImprisonmentStatusMappingDto(

  @Schema(description = "Imprisonment status id in DPS", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", required = true)
  val dpsId: UUID,

  @Schema(description = "NOMIS booking id", example = "12345", required = true)
  val nomisBookingId: Long,

  @Schema(description = "NOMIS sequence number within the booking", example = "1", required = true)
  val nomisSequenceNumber: Int,

  @Schema(description = "Label (a timestamp for migrated ids)")
  @field:Size(max = 20)
  val label: String? = null,

  @Schema(description = "Mapping type")
  val mappingType: LegalStatusMappingType = LegalStatusMappingType.DPS_CREATED,

  @Schema(description = "Date-time the mapping was created")
  val whenCreated: LocalDateTime? = null,
) {
  constructor(mapping: LegalStatusMapping) : this(
    dpsId = mapping.dpsId,
    nomisBookingId = mapping.nomisBookingId,
    nomisSequenceNumber = mapping.nomisSequenceNumber,
    label = mapping.label,
    mappingType = mapping.mappingType,
    whenCreated = mapping.whenCreated,
  )

  fun toMapping() = LegalStatusMapping(
    dpsId = dpsId,
    nomisBookingId = nomisBookingId,
    nomisSequenceNumber = nomisSequenceNumber,
    label = label,
    mappingType = mappingType,
  )
}
