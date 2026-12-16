package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.PartCompatibilityEntity;

/**
 * Spring Data JPA repository for PartCompatibilityEntity.
 */
interface SpringDataPartCompatibilityRepository
    extends JpaRepository<PartCompatibilityEntity, Integer> {

  List<PartCompatibilityEntity> findByRequestedPartNumberOrderByIdAsc(String requestedPartNumber);

  Optional<PartCompatibilityEntity> findByRequestedPartNumberAndAlternativePartNumber(
      String requestedPartNumber, String alternativePartNumber);
}
