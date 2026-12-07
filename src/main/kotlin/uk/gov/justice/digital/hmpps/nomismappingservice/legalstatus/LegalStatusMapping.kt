package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Transient
import org.springframework.data.domain.Persistable
import java.time.LocalDateTime
import java.util.UUID

data class LegalStatusMapping(

  @Id
  val dpsId: UUID,

  val nomisBookingId: Long,

  val nomisSequenceNumber: Int,

  /**
   * ISO timestamp of batch job if a migration
   */
  val label: String? = null,

  val mappingType: LegalStatusMappingType,

  @Transient
  @Value("false")
  val new: Boolean = true,

  val whenCreated: LocalDateTime? = null,
) : Persistable<UUID> {

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is LegalStatusMapping) return false

    return dpsId == other.dpsId
  }

  override fun hashCode(): Int = dpsId.hashCode()

  override fun isNew(): Boolean = new

  override fun getId(): UUID = dpsId
}

enum class LegalStatusMappingType {
  MIGRATED,
  NOMIS_CREATED,
  DPS_CREATED,
}
