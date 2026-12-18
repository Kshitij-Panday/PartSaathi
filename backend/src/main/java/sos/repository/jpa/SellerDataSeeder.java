package sos.repository.jpa;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sos.model.InventoryItem;
import sos.repository.jpa.entity.InventoryItemEntity;
import sos.repository.jpa.entity.PartCompatibilityEntity;
import sos.repository.jpa.entity.SellerEntity;
import sos.repository.jpa.entity.SpecDifference;

/**
 * Idempotently seeds the 5 demo sellers, initial inventory metadata, and initial compatibility
 * records when absent in PostgreSQL. Existing sellers, credibility counters, and inventory
 * quantities/prices are never overwritten on restart.
 */
@Component
@Profile("!memory & !render")
public class SellerDataSeeder implements ApplicationRunner {

  private record SeedPart(
      String partNumber, String category, String description, Map<String, String> specs) {}

  private record SeedSeller(
      String name, String kind, int km, int helped, int asked, int taken, List<SeedPart> stock) {}

  private static final Map<String, String> SPECS_6205_2RS =
      Map.of("bore", "25mm", "outerDiameter", "52mm", "width", "15mm", "closure", "2RS");
  private static final Map<String, String> SPECS_6205_ZZ =
      Map.of("bore", "25mm", "outerDiameter", "52mm", "width", "15mm", "closure", "ZZ");
  private static final Map<String, String> SPECS_B42_BELT =
      Map.of("profile", "B", "insideLength", "42 in");

  private static final List<SeedSeller> INITIAL_SELLERS =
      List.of(
          new SeedSeller(
              "Factory A",
              "factory",
              2,
              8,
              9,
              3,
              List.of(
                  new SeedPart(
                      "6205-2RS", "BEARING", "Deep groove ball bearing (2RS)", SPECS_6205_2RS))),
          new SeedSeller(
              "Dealer B",
              "dealer",
              4,
              15,
              18,
              0,
              List.of(
                  new SeedPart(
                      "6205-2RS", "BEARING", "Deep groove ball bearing (2RS)", SPECS_6205_2RS),
                  new SeedPart("B-42 BELT", "BELT", "Classical V-belt B-42", SPECS_B42_BELT))),
          new SeedSeller(
              "Factory C",
              "factory",
              1,
              1,
              8,
              9,
              List.of(
                  new SeedPart(
                      "6205-2RS", "BEARING", "Deep groove ball bearing (2RS)", SPECS_6205_2RS))),
          new SeedSeller("Repair D", "repair", 3, 5, 6, 0, List.of()),
          new SeedSeller(
              "Factory E",
              "factory",
              6,
              0,
              0,
              0,
              List.of(
                  new SeedPart(
                      "6205-ZZ", "BEARING", "Deep groove ball bearing (ZZ)", SPECS_6205_ZZ))));

  private final SpringDataSellerRepository sellerRepository;
  private final SpringDataInventoryRepository inventoryRepository;
  private final SpringDataPartCompatibilityRepository compatibilityRepository;

  public SellerDataSeeder(
      SpringDataSellerRepository sellerRepository,
      SpringDataInventoryRepository inventoryRepository,
      SpringDataPartCompatibilityRepository compatibilityRepository) {
    this.sellerRepository = sellerRepository;
    this.inventoryRepository = inventoryRepository;
    this.compatibilityRepository = compatibilityRepository;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    seedSellersIfMissing();
    backfillInventoryMetadataIfNull();
    seedCompatibilityRecordsIfMissing();
  }

  private void seedSellersIfMissing() {
    Instant now = Instant.now();
    for (SeedSeller seed : INITIAL_SELLERS) {
      if (sellerRepository.findByName(seed.name()).isPresent()) {
        continue;
      }
      SellerEntity entity =
          new SellerEntity(
              seed.name(), seed.kind(), seed.km(), seed.helped(), seed.asked(), seed.taken());
      for (SeedPart part : seed.stock()) {
        entity
            .getInventoryItems()
            .add(
                new InventoryItemEntity(
                    entity,
                    part.partNumber(),
                    InventoryItem.normalizePartNumber(part.partNumber()),
                    null,
                    part.description(),
                    part.category(),
                    1,
                    null,
                    part.specs(),
                    true,
                    now));
      }
      sellerRepository.save(entity);
    }
  }

  private void backfillInventoryMetadataIfNull() {
    List<InventoryItemEntity> unnormalized = inventoryRepository.findByNormalizedPartNumberIsNull();
    for (InventoryItemEntity item : unnormalized) {
      String norm = InventoryItem.normalizePartNumber(item.getPartNumber());
      item.setNormalizedPartNumber(norm);
      if ("6205-2RS".equals(norm)) {
        item.setCategory("BEARING");
        if (item.getDescription() == null) {
          item.setDescription("Deep groove ball bearing (2RS)");
        }
        if (item.getSpecifications().isEmpty()) {
          item.setSpecifications(new LinkedHashMap<>(SPECS_6205_2RS));
        }
      } else if ("6205-ZZ".equals(norm)) {
        item.setCategory("BEARING");
        if (item.getDescription() == null) {
          item.setDescription("Deep groove ball bearing (ZZ)");
        }
        if (item.getSpecifications().isEmpty()) {
          item.setSpecifications(new LinkedHashMap<>(SPECS_6205_ZZ));
        }
      } else if ("B-42 BELT".equals(norm)) {
        item.setCategory("BELT");
        if (item.getDescription() == null) {
          item.setDescription("Classical V-belt B-42");
        }
        if (item.getSpecifications().isEmpty()) {
          item.setSpecifications(new LinkedHashMap<>(SPECS_B42_BELT));
        }
      }
      inventoryRepository.save(item);
    }
  }

  private void seedCompatibilityRecordsIfMissing() {
    seedCompatibility(
        new PartCompatibilityEntity(
            "6205-2RS",
            "6205-ZZ",
            "BEARING",
            "POTENTIAL_FUNCTIONAL_ALTERNATIVE",
            List.of(new SpecDifference("closure", "Rubber contact seals", "Metal shields")),
            List.of(
                "Check contamination exposure",
                "Verify operating environment",
                "Confirm application suitability"),
            "ISO 15 6205 envelope dimensions (25x52x15mm); closure differs (2RS vs ZZ)",
            "PENDING_APPLICATION_REVIEW",
            true));

    seedCompatibility(
        new PartCompatibilityEntity(
            "6205-2RS",
            "6206-2RS",
            "BEARING",
            "INCOMPATIBLE",
            List.of(
                new SpecDifference("bore", "25mm", "30mm"),
                new SpecDifference("outerDiameter", "52mm", "62mm")),
            List.of(),
            "ISO 15 dimensional mismatch: 6205 (25x52x15mm) vs 6206 (30x62x16mm)",
            "VERIFIED_INCOMPATIBLE",
            false));
  }

  private void seedCompatibility(PartCompatibilityEntity candidate) {
    if (compatibilityRepository
        .findByRequestedPartNumberAndAlternativePartNumber(
            candidate.getRequestedPartNumber(), candidate.getAlternativePartNumber())
        .isEmpty()) {
      compatibilityRepository.save(candidate);
    }
  }
}
