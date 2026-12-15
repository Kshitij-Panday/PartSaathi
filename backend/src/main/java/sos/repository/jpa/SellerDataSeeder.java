package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sos.repository.jpa.entity.InventoryItemEntity;
import sos.repository.jpa.entity.SellerEntity;

/**
 * Idempotently seeds the 5 demo sellers and initial inventory when absent in PostgreSQL.
 * Existing sellers, credibility counters, and inventory items are never overwritten on restart.
 */
@Component
@Profile("!memory")
public class SellerDataSeeder implements ApplicationRunner {

  private record SeedSeller(
      String name, String kind, int km, int helped, int asked, int taken, List<String> stock) {}

  private static final List<SeedSeller> INITIAL_SELLERS =
      List.of(
          new SeedSeller("Factory A", "factory", 2, 8, 9, 3, List.of("6205-2RS")),
          new SeedSeller("Dealer B", "dealer", 4, 15, 18, 0, List.of("6205-2RS", "B-42 BELT")),
          new SeedSeller("Factory C", "factory", 1, 1, 8, 9, List.of("6205-2RS")),
          new SeedSeller("Repair D", "repair", 3, 5, 6, 0, List.of()),
          new SeedSeller("Factory E", "factory", 6, 0, 0, 0, List.of("6205-ZZ")));

  private final SpringDataSellerRepository sellerRepository;

  public SellerDataSeeder(SpringDataSellerRepository sellerRepository) {
    this.sellerRepository = sellerRepository;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    Instant now = Instant.now();
    for (SeedSeller seed : INITIAL_SELLERS) {
      if (sellerRepository.findByName(seed.name()).isPresent()) {
        continue;
      }
      SellerEntity entity =
          new SellerEntity(
              seed.name(), seed.kind(), seed.km(), seed.helped(), seed.asked(), seed.taken());
      for (String partNumber : seed.stock()) {
        entity
            .getInventoryItems()
            .add(new InventoryItemEntity(entity, partNumber, 1, null, now));
      }
      sellerRepository.save(entity);
    }
  }
}
