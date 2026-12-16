package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.CompatibilityClassification;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.PartCompatibility;
import sos.model.PartSpecDifference;
import sos.repository.PartCompatibilityRepository;
import sos.repository.jpa.entity.PartCompatibilityEntity;
import sos.repository.jpa.entity.SpecDifference;

/**
 * PostgreSQL/JPA adapter for PartCompatibilityRepository.
 */
@Repository
@Profile("!memory")
public class JpaPartCompatibilityRepository implements PartCompatibilityRepository {

  private final SpringDataPartCompatibilityRepository compatibilityRepository;

  public JpaPartCompatibilityRepository(
      SpringDataPartCompatibilityRepository compatibilityRepository) {
    this.compatibilityRepository = compatibilityRepository;
  }

  @Override
  public List<PartCompatibility> findByRequestedPartNumber(String normalizedRequestedPartNumber) {
    return compatibilityRepository
        .findByRequestedPartNumberOrderByIdAsc(
            InventoryItem.normalizePartNumber(normalizedRequestedPartNumber))
        .stream()
        .map(this::toDomain)
        .toList();
  }

  @Override
  public Optional<PartCompatibility> findByRequestedPartNumberAndAlternativePartNumber(
      String normalizedRequestedPartNumber, String normalizedAlternativePartNumber) {
    return compatibilityRepository
        .findByRequestedPartNumberAndAlternativePartNumber(
            InventoryItem.normalizePartNumber(normalizedRequestedPartNumber),
            InventoryItem.normalizePartNumber(normalizedAlternativePartNumber))
        .map(this::toDomain);
  }

  @Override
  public PartCompatibility save(PartCompatibility compatibility) {
    String reqNorm = InventoryItem.normalizePartNumber(compatibility.requestedPartNumber());
    String altNorm = InventoryItem.normalizePartNumber(compatibility.alternativePartNumber());
    List<SpecDifference> diffs =
        compatibility.specificationDifferences().stream()
            .map(d -> new SpecDifference(d.attribute(), d.requested(), d.alternative()))
            .toList();
    PartCompatibilityEntity entity =
        new PartCompatibilityEntity(
            reqNorm,
            altNorm,
            compatibility.category().name(),
            compatibility.classification().name(),
            diffs,
            compatibility.requiredChecks(),
            compatibility.evidenceReference(),
            compatibility.verificationStatus(),
            compatibility.approvalRequired());
    return toDomain(compatibilityRepository.save(entity));
  }

  private PartCompatibility toDomain(PartCompatibilityEntity entity) {
    List<PartSpecDifference> diffs =
        entity.getSpecificationDifferences().stream()
            .map(d -> new PartSpecDifference(d.attribute(), d.requested(), d.alternative()))
            .toList();
    return new PartCompatibility(
        entity.getId(),
        entity.getRequestedPartNumber(),
        entity.getAlternativePartNumber(),
        PartCategory.fromStringOrDefault(entity.getCategory()),
        CompatibilityClassification.valueOf(entity.getClassification()),
        diffs,
        List.copyOf(entity.getRequiredChecks()),
        entity.getEvidenceReference(),
        entity.getVerificationStatus(),
        entity.isApprovalRequired());
  }
}
