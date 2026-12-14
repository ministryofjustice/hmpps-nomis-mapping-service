package uk.gov.justice.digital.hmpps.nomismappingservice.movements.release.migration

import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface ReleaseDetailsMigrationRepository : CoroutineCrudRepository<ReleaseDetailsMigration, String>
