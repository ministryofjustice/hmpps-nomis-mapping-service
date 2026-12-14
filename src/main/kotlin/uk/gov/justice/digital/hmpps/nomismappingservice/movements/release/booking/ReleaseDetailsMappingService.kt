package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.booking

import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.nomismappingservice.service.NotFoundException
import java.util.UUID

@Service
class ReleaseDetailsMappingService(
  private val repository: ReleaseDetailsMappingRepository,
) {

  suspend fun getMappingByNomisBookingId(nomisBookingId: Long) = repository.findById(nomisBookingId)
    ?.toMappingDto()
    ?: throw NotFoundException("Release details mapping for NOMIS booking id $nomisBookingId not found")

  /**
   * Creates the mapping, or replaces the DPS id and mapping type if the booking is already mapped.
   *
   * @throws DuplicateKeyException if the DPS id is mapped to a different booking
   */
  suspend fun upsertMapping(mappingDto: ReleaseDetailsMappingDto) {
    try {
      repository.upsert(mappingDto)
    } catch (e: DuplicateKeyException) {
      // Postgres only arbitrates on the booking key, so a concurrent insert of the same booking and DPS id can
      // still violate the DPS id constraint. If the DPS id now belongs to this booking, retry as an update.
      if (getMappingByDpsIdOrNull(mappingDto.dpsId)?.nomisBookingId != mappingDto.nomisBookingId) throw e
      repository.upsert(mappingDto)
    }
  }

  suspend fun getMappingByDpsId(dpsId: UUID) = getMappingByDpsIdOrNull(dpsId)
    ?: throw NotFoundException("Release details mapping for DPS id $dpsId not found")

  suspend fun getMappingByDpsIdOrNull(dpsId: UUID) = repository.findByDpsId(dpsId)?.toMappingDto()
}

fun ReleaseDetailsMapping.toMappingDto() = ReleaseDetailsMappingDto(nomisBookingId, dpsId, mappingType)

private suspend fun ReleaseDetailsMappingRepository.upsert(mapping: ReleaseDetailsMappingDto) = upsert(mapping.nomisBookingId, mapping.dpsId, mapping.mappingType.name)
