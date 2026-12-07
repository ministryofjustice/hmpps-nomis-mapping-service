package uk.gov.justice.digital.hmpps.nomismappingservice.legalstatus

import com.microsoft.applicationinsights.TelemetryClient
import kotlinx.coroutines.flow.collect
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.nomismappingservice.config.DuplicateMappingException
import uk.gov.justice.digital.hmpps.nomismappingservice.service.NotFoundException

@Service
@Transactional(readOnly = true)
class LegalStatusMappingService(
  private val repository: LegalStatusMappingRepository,
  private val telemetryClient: TelemetryClient,
) {
  private companion object {
    private val log = LoggerFactory.getLogger(this::class.java)
  }

  @Transactional
  suspend fun createMapping(mapping: LegalStatusMappingDto) {
    repository.findOneByNomisBookingIdAndNomisSequenceNumber(mapping.nomisBookingId, mapping.nomisSequenceNumber)
      ?.let { LegalStatusMappingDto(it) }
      ?.let { existing ->
        if (existing.dpsId == mapping.dpsId) {
          log.debug("Not creating legal status mapping as it already exists: {}", existing)
          return
        }
        throw DuplicateMappingException(
          messageIn = "Legal status mapping already exists",
          duplicate = mapping,
          existing = existing,
        )
      }

    repository.save(mapping.toMapping())
    telemetryClient.trackEvent(
      "legal-status-mapping-created",
      mapOf(
        "dpsId" to mapping.dpsId.toString(),
        "nomisBookingId" to mapping.nomisBookingId.toString(),
        "nomisSequenceNumber" to mapping.nomisSequenceNumber.toString(),
        "batchId" to mapping.label,
      ),
      null,
    )
  }

  @Transactional
  suspend fun createMappings(mappings: List<LegalStatusMappingDto>) {
    repository.saveAll(mappings.map { it.toMapping() }).collect()
  }

  suspend fun getMappingByNomisId(nomisBookingId: Long, nomisSequenceNumber: Int): LegalStatusMappingDto = repository
    .findOneByNomisBookingIdAndNomisSequenceNumber(nomisBookingId, nomisSequenceNumber)
    ?.let { LegalStatusMappingDto(it) }
    ?: throw NotFoundException("Legal status mapping with nomisBookingId=$nomisBookingId, nomisSequenceNumber=$nomisSequenceNumber not found")

  @Transactional
  suspend fun deleteMappingByNomisId(nomisBookingId: Long, nomisSequenceNumber: Int) {
    repository.deleteByNomisBookingIdAndNomisSequenceNumber(nomisBookingId, nomisSequenceNumber)
  }

  suspend fun findExistingMappingSimilarTo(mapping: LegalStatusMappingDto): LegalStatusMappingDto? = (
    repository.findOneByNomisBookingIdAndNomisSequenceNumber(mapping.nomisBookingId, mapping.nomisSequenceNumber)
      ?: repository.findById(mapping.dpsId)
    )?.let { LegalStatusMappingDto(it) }
}
