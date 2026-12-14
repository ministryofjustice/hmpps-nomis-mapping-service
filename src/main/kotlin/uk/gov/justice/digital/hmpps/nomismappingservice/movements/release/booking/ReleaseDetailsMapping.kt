package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Transient
import org.springframework.data.domain.Persistable
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType
import java.time.LocalDateTime
import java.util.UUID

data class ReleaseDetailsMapping(

  @Id
  val nomisBookingId: Long,

  val dpsId: UUID,

  /**
   * ISO timestamp of batch job if a migration
   */
  val label: String? = null,

  val mappingType: ReleaseDetailsMappingType,

  @Transient
  @Value("false")
  val new: Boolean = true,

  val whenCreated: LocalDateTime? = null,

  val whenUpdated: LocalDateTime? = null,

) : Persistable<Long> {

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ReleaseDetailsMapping) return false

    return nomisBookingId == other.nomisBookingId
  }

  override fun hashCode(): Int = nomisBookingId.hashCode()

  override fun isNew(): Boolean = new

  override fun getId(): Long = nomisBookingId
}
