package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.migration

import kotlinx.coroutines.flow.count
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.ReleaseDetailsMappingType.MIGRATED
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking.ReleaseDetailsMapping
import uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking.ReleaseDetailsMappingRepository

@Service
class ReleaseDetailsMigrationService(
  private val mappingRepository: ReleaseDetailsMappingRepository,
  private val migrationRepository: ReleaseDetailsMigrationRepository,
) {

  /**
   * Replaces the mappings for the requested bookings in one transaction.
   *
   * @throws org.springframework.dao.DuplicateKeyException if a DPS id is mapped to a booking not in the request
   */
  @Transactional
  suspend fun createMigrationMappings(mappings: ReleaseDetailsMappingsDto) {
    mappingRepository.deleteByNomisBookingIdIn(mappings.bookings.map { it.bookingId })

    mappings.bookings
      .map { it.toEntity(mappings.migrationId) }
      .also { mappingRepository.saveAll(it).count() }

    migrationRepository.deleteById(mappings.offenderNo)
    migrationRepository.save(ReleaseDetailsMigration(mappings.offenderNo, mappings.migrationId))
  }

  suspend fun getMappingsByBookingIds(bookingIds: List<Long>): List<ReleaseDetailsBookingMappingDto> {
    if (bookingIds.isEmpty()) return listOf()

    return mappingRepository.findByNomisBookingIdIn(bookingIds)
      .map { ReleaseDetailsBookingMappingDto(bookingId = it.nomisBookingId, dpsId = it.dpsId) }
  }
}

private fun ReleaseDetailsBookingMappingDto.toEntity(migrationId: String) = ReleaseDetailsMapping(
  nomisBookingId = bookingId,
  dpsId = dpsId,
  label = migrationId,
  mappingType = MIGRATED,
)
