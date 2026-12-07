package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface LegalStatusMappingRepository : CoroutineCrudRepository<LegalStatusMapping, UUID> {
  suspend fun findOneByNomisBookingIdAndNomisSequenceNumber(nomisBookingId: Long, nomisSequenceNumber: Int): LegalStatusMapping?

  @Modifying
  suspend fun deleteByNomisBookingIdAndNomisSequenceNumber(nomisBookingId: Long, nomisSequenceNumber: Int): Int
}
