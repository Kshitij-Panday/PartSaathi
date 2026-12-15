package sos.repository.jpa;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Seller;
import sos.repository.SellerRepository;
import sos.repository.jpa.entity.InventoryItemEntity;
import sos.repository.jpa.entity.SellerEntity;

/**
 * PostgreSQL/JPA adapter for SellerRepository.
 */
@Repository
@Profile("!memory")
public class JpaSellerRepository implements SellerRepository {

  private final SpringDataSellerRepository sellerRepository;

  public JpaSellerRepository(SpringDataSellerRepository sellerRepository) {
    this.sellerRepository = sellerRepository;
  }

  @Override
  public Optional<Seller> findById(int id) {
    return sellerRepository.findWithInventoryById(id).map(this::toDomain);
  }

  @Override
  public List<Seller> findAll() {
    return sellerRepository.findAllByOrderByIdAsc().stream().map(this::toDomain).toList();
  }

  @Override
  public Seller save(Seller seller) {
    SellerEntity entity =
        seller.getId() > 0
            ? sellerRepository.findWithInventoryById(seller.getId()).orElse(null)
            : null;

    if (entity == null) {
      entity =
          new SellerEntity(
              seller.getName(),
              seller.getKind(),
              seller.getKm(),
              seller.getHelped(),
              seller.getAsked(),
              seller.getTaken());
    } else {
      entity.setName(seller.getName());
      entity.setKind(seller.getKind());
      entity.setKm(seller.getKm());
      entity.setHelped(seller.getHelped());
      entity.setAsked(seller.getAsked());
      entity.setTaken(seller.getTaken());
    }

    syncInventory(entity, seller.getStock());
    SellerEntity saved = sellerRepository.save(entity);
    return toDomain(saved);
  }

  @Override
  public boolean existsById(int id) {
    return sellerRepository.existsById(id);
  }

  private void syncInventory(SellerEntity entity, Set<String> desiredParts) {
    Map<String, InventoryItemEntity> existingByPart =
        entity.getInventoryItems().stream()
            .collect(
                Collectors.toMap(
                    InventoryItemEntity::getPartNumber, Function.identity(), (a, b) -> a));

    entity.getInventoryItems().removeIf(item -> !desiredParts.contains(item.getPartNumber()));

    Instant now = Instant.now();
    for (String partNumber : desiredParts) {
      if (!existingByPart.containsKey(partNumber)) {
        entity.getInventoryItems().add(new InventoryItemEntity(entity, partNumber, 1, null, now));
      }
    }
  }

  private Seller toDomain(SellerEntity entity) {
    Set<String> stock =
        entity.getInventoryItems().stream()
            .filter(item -> item.getQuantity() > 0)
            .map(InventoryItemEntity::getPartNumber)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    return new Seller(
        entity.getId(),
        entity.getName(),
        entity.getKind(),
        entity.getKm(),
        entity.getHelped(),
        entity.getAsked(),
        entity.getTaken(),
        stock);
  }
}
