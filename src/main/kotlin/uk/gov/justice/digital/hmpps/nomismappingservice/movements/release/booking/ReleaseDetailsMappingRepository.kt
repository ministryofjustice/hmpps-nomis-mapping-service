package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ReleaseDetailsMappingRepository : CoroutineCrudRepository<ReleaseDetailsMapping, Long> {
  suspend fun findByDpsId(dpsId: UUID): ReleaseDetailsMapping?
  suspend fun findByNomisBookingIdIn(nomisBookingIds: Collection<Long>): List<ReleaseDetailsMapping>
  suspend fun deleteByNomisBookingIdIn(nomisBookingIds: Collection<Long>)

  /**
   * Atomically inserts the mapping, or replaces the DPS id and mapping type of the booking's existing mapping.
   * An identical existing mapping is left untouched, including `when_updated`.
   * A DPS id already mapped to a different booking still violates `release_details_mapping_dps_id_unique`.
   */
  @Modifying
  @Query(
    """
    INSERT INTO release_details_mapping (nomis_booking_id, dps_id, mapping_type)
    VALUES (:nomisBookingId, :dpsId, :mappingType)
    ON CONFLICT (nomis_booking_id) DO UPDATE
    SET dps_id = EXCLUDED.dps_id, mapping_type = EXCLUDED.mapping_type, when_updated = now()
    WHERE (release_details_mapping.dps_id, release_details_mapping.mapping_type)
      IS DISTINCT FROM (EXCLUDED.dps_id, EXCLUDED.mapping_type)
    """,
  )
  suspend fun upsert(nomisBookingId: Long, dpsId: UUID, mappingType: String): Int
}
