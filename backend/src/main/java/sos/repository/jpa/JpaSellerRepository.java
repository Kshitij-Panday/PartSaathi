package sos.repository.jpa;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.InventoryItem;
import sos.model.Seller;
import sos.repository.SellerRepository;
import sos.repository.jpa.entity.InventoryItemEntity;
import sos.repository.jpa.entity.SellerEntity;
import sos.whatsapp.service.PhoneNumberNormalizer;

/**
 * PostgreSQL/JPA adapter for SellerRepository.
 * Inventory mutations are owned by InventoryRepository; saving seller counters never deletes or overwrites inventory.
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
  public Optional<Seller> findByWhatsappPhone(String whatsappPhone) {
    if (whatsappPhone == null || whatsappPhone.isBlank()) {
      return Optional.empty();
    }
    String normalized;
    try {
      normalized = PhoneNumberNormalizer.normalize(whatsappPhone);
    } catch (IllegalArgumentException ex) {
      return Optional.empty();
    }
    return sellerRepository.findByWhatsappPhone(normalized).map(this::toDomain);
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
      Instant now = Instant.now();
      for (String partNumber : seller.getStock()) {
        String normalized = InventoryItem.normalizePartNumber(partNumber);
        entity
            .getInventoryItems()
            .add(new InventoryItemEntity(entity, normalized, 1, null, now));
      }
    } else {
      entity.setName(seller.getName());
      entity.setKind(seller.getKind());
      entity.setKm(seller.getKm());
      entity.setHelped(seller.getHelped());
      entity.setAsked(seller.getAsked());
      entity.setTaken(seller.getTaken());
    }
    entity.setWhatsappPhone(seller.getWhatsappPhone());

    SellerEntity saved = sellerRepository.save(entity);
    return toDomain(saved);
  }

  @Override
  public boolean existsById(int id) {
    return sellerRepository.existsById(id);
  }

  private Seller toDomain(SellerEntity entity) {
    Set<String> stock =
        entity.getInventoryItems().stream()
            .filter(item -> item.isActive() && item.getQuantity() > 0)
            .map(
                item ->
                    item.getNormalizedPartNumber() != null
                        ? item.getNormalizedPartNumber()
                        : InventoryItem.normalizePartNumber(item.getPartNumber()))
            .collect(Collectors.toCollection(LinkedHashSet::new));
    return new Seller(
        entity.getId(),
        entity.getName(),
        entity.getKind(),
        entity.getKm(),
        entity.getHelped(),
        entity.getAsked(),
        entity.getTaken(),
        entity.getWhatsappPhone(),
        stock);
  }
}
