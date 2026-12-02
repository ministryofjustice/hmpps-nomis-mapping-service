package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.nomismappingservice.service.NotFoundException

@Service
class ReleaseDetailsMappingService(
  private val repository: ReleaseDetailsMappingRepository,
) {

  suspend fun getMappingByNomisBookingId(nomisBookingId: Long) = repository.findById(nomisBookingId)
    ?.toMappingDto()
    ?: throw NotFoundException("Release details mapping for NOMIS booking id $nomisBookingId not found")
}

fun ReleaseDetailsMapping.toMappingDto() = ReleaseDetailsMappingDto(nomisBookingId, dpsId, mappingType)
