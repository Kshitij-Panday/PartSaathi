package sos.repository.memory;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.CompatibilityClassification;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.PartCompatibility;
import sos.model.PartSpecDifference;
import sos.repository.PartCompatibilityRepository;

/**
 * In-memory PartCompatibilityRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryPartCompatibilityRepository implements PartCompatibilityRepository {

  private final List<PartCompatibility> records = new CopyOnWriteArrayList<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  public InMemoryPartCompatibilityRepository() {
    save(
        new PartCompatibility(
            null,
            "6205-2RS",
            "6205-ZZ",
            PartCategory.BEARING,
            CompatibilityClassification.POTENTIAL_FUNCTIONAL_ALTERNATIVE,
            List.of(new PartSpecDifference("closure", "Rubber contact seals", "Metal shields")),
            List.of(
                "Check contamination exposure",
                "Verify operating environment",
                "Confirm application suitability"),
            "ISO 15 6205 envelope dimensions (25x52x15mm); closure differs (2RS vs ZZ)",
            "PENDING_APPLICATION_REVIEW",
            true));
    save(
        new PartCompatibility(
            null,
            "6205-2RS",
            "6206-2RS",
            PartCategory.BEARING,
            CompatibilityClassification.INCOMPATIBLE,
            List.of(
                new PartSpecDifference("bore", "25mm", "30mm"),
                new PartSpecDifference("outerDiameter", "52mm", "62mm")),
            List.of(),
            "ISO 15 dimensional mismatch: 6205 (25x52x15mm) vs 6206 (30x62x16mm)",
            "VERIFIED_INCOMPATIBLE",
            false));
  }

  @Override
  public List<PartCompatibility> findByRequestedPartNumber(String normalizedRequestedPartNumber) {
    String norm = InventoryItem.normalizePartNumber(normalizedRequestedPartNumber);
    return records.stream().filter(r -> r.requestedPartNumber().equals(norm)).toList();
  }

  @Override
  public Optional<PartCompatibility> findByRequestedPartNumberAndAlternativePartNumber(
      String normalizedRequestedPartNumber, String normalizedAlternativePartNumber) {
    String reqNorm = InventoryItem.normalizePartNumber(normalizedRequestedPartNumber);
    String altNorm = InventoryItem.normalizePartNumber(normalizedAlternativePartNumber);
    return records.stream()
        .filter(
            r ->
                r.requestedPartNumber().equals(reqNorm)
                    && r.alternativePartNumber().equals(altNorm))
        .findFirst();
  }

  @Override
  public PartCompatibility save(PartCompatibility compatibility) {
    int id = compatibility.id() != null ? compatibility.id() : nextId.getAndIncrement();
    PartCompatibility stored =
        new PartCompatibility(
            id,
            InventoryItem.normalizePartNumber(compatibility.requestedPartNumber()),
            InventoryItem.normalizePartNumber(compatibility.alternativePartNumber()),
            compatibility.category(),
            compatibility.classification(),
            compatibility.specificationDifferences(),
            compatibility.requiredChecks(),
            compatibility.evidenceReference(),
            compatibility.verificationStatus(),
            compatibility.approvalRequired());
    records.add(stored);
    return stored;
  }
}
