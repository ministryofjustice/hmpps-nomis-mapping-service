package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release

import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ReleaseDetailsMappingRepository : CoroutineCrudRepository<ReleaseDetailsMapping, Long> {
  suspend fun findByDpsId(dpsId: UUID): ReleaseDetailsMapping?
}
