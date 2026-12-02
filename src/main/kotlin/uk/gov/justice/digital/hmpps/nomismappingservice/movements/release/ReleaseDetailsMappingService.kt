package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.nomismappingservice.service.NotFoundException
import java.time.LocalDateTime
import java.util.UUID

@Service
class ReleaseDetailsMappingService(
  private val repository: ReleaseDetailsMappingRepository,
) {

  suspend fun getMappingByNomisBookingId(nomisBookingId: Long) = repository.findById(nomisBookingId)
    ?.toMappingDto()
    ?: throw NotFoundException("Release details mapping for NOMIS booking id $nomisBookingId not found")

  /** Creates the mapping, or replaces the DPS id and mapping type if the booking is already mapped. */
  @Transactional
  suspend fun upsertMapping(mappingDto: ReleaseDetailsMappingDto) {
    val existing = repository.findById(mappingDto.nomisBookingId)
    when {
      existing == null -> repository.save(mappingDto.toMapping())
      existing.toMappingDto() != mappingDto -> repository.save(
        existing.copy(dpsId = mappingDto.dpsId, mappingType = mappingDto.mappingType, whenUpdated = LocalDateTime.now()),
      )
    }
  }

  suspend fun getMappingByDpsId(dpsId: UUID) = repository.findByDpsId(dpsId)?.toMappingDto()
}

fun ReleaseDetailsMappingDto.toMapping() = ReleaseDetailsMapping(nomisBookingId, dpsId, mappingType = mappingType)

fun ReleaseDetailsMapping.toMappingDto() = ReleaseDetailsMappingDto(nomisBookingId, dpsId, mappingType)
