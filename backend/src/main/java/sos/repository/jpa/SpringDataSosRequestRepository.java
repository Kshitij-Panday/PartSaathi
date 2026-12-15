package sos.repository.jpa;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.SosRequestEntity;

/**
 * Spring Data JPA repository for SosRequestEntity.
 */
interface SpringDataSosRequestRepository extends JpaRepository<SosRequestEntity, Integer> {

  @EntityGraph(attributePaths = {"buyer", "acceptedSeller", "matches", "matches.seller"})
  Optional<SosRequestEntity> findWithDetailsById(int id);
}
