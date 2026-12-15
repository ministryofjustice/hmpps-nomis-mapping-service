package uk.gov.justice.digital.hmpps.nomismappingservice.coreperson.aliasidentifier

import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface OffenderIdentifierMappingRepository : CoroutineCrudRepository<OffenderIdentifierMapping, String> {
  suspend fun findOneByNomisOffenderIdAndNomisIdentifierSequence(nomisOffenderId: Long, nomisIdentifierSequence: Int): OffenderIdentifierMapping?
  suspend fun findOneByCprId(cprId: String): OffenderIdentifierMapping?
  suspend fun findAllByNomisOffenderIdIn(nomisOffenderIds: List<Long>): List<OffenderIdentifierMapping>
  suspend fun deleteByNomisOffenderIdAndNomisIdentifierSequence(nomisOffenderId: Long, nomisIdentifierSequence: Int)
  suspend fun deleteAllByNomisPrisonNumber(nomisPrisonNumber: String)
  suspend fun deleteAllByNomisOffenderId(nomisOffenderId: Long)

  @Modifying
  @Query(
    """UPDATE offender_identifier_mapping SET nomis_offender_id = :newOffenderId, nomis_identifier_sequence = :newSequence
      WHERE nomis_offender_id = :oldOffenderId AND nomis_identifier_sequence = :oldSequence""",
  )
  suspend fun moveIdentifier(oldOffenderId: Long, oldSequence: Int, newOffenderId: Long, newSequence: Int): Int
}
