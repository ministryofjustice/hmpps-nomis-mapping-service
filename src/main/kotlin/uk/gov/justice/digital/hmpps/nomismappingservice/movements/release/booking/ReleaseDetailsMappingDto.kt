package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType
import java.util.UUID

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Mapping for the release details of a single booking")
data class ReleaseDetailsMappingDto(
  @Schema(description = "The NOMIS ID of the booking", example = "12345")
  val nomisBookingId: Long,
  @Schema(description = "The DPS release details id", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
  val dpsId: UUID,
  @Schema(description = "The source of the mapping", example = "NOMIS_CREATED")
  val mappingType: ReleaseDetailsMappingType,
)
