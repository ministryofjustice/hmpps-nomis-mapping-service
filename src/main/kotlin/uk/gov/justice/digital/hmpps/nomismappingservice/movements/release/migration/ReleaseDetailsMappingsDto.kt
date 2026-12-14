package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.migration

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Release details mappings for all of a prisoner's bookings")
data class ReleaseDetailsMappingsDto(
  @Schema(description = "The NOMIS offender number", example = "A1234BC")
  val offenderNo: String,
  @Schema(description = "The mappings for each booking")
  val bookings: List<ReleaseDetailsBookingMappingDto>,
  @Schema(description = "The migration unique identifier", example = "2025-08-11T15:34:43")
  val migrationId: String,
)

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Mapping for the release details of a single booking")
data class ReleaseDetailsBookingMappingDto(
  @Schema(description = "The NOMIS ID of the booking", example = "12345")
  val bookingId: Long,
  @Schema(description = "The DPS release details id", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
  val dpsId: UUID,
)
