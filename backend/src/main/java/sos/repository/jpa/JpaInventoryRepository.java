package sos.repository.jpa;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryRepository;
import sos.repository.jpa.entity.InventoryItemEntity;
import sos.repository.jpa.entity.SellerEntity;

/**
 * PostgreSQL/JPA adapter for InventoryRepository.
 */
@Repository
@Profile("!memory")
public class JpaInventoryRepository implements InventoryRepository {

  private final SpringDataInventoryRepository inventoryRepository;
  private final SpringDataSellerRepository sellerRepository;

  public JpaInventoryRepository(
      SpringDataInventoryRepository inventoryRepository,
      SpringDataSellerRepository sellerRepository) {
    this.inventoryRepository = inventoryRepository;
    this.sellerRepository = sellerRepository;
  }

  @Override
  public InventoryItem save(InventoryItem item) {
    InventoryItemEntity entity;
    if (item.id() == null) {
      SellerEntity seller =
          sellerRepository
              .findById(item.sellerId())
              .orElseThrow(() -> new NoSuchElementException("Seller not found"));
      entity =
          new InventoryItemEntity(
              seller,
              item.partNumber(),
              item.normalizedPartNumber(),
              item.manufacturer(),
              item.description(),
              item.category().name(),
              item.quantity(),
              item.price(),
              item.specifications(),
              item.active(),
              item.updatedAt() != null ? item.updatedAt() : Instant.now());
    } else {
      entity =
          inventoryRepository
              .findWithSellerById(item.id())
              .orElseThrow(() -> new NoSuchElementException("Inventory item not found"));
      entity.setPartNumber(item.partNumber());
      entity.setNormalizedPartNumber(item.normalizedPartNumber());
      entity.setManufacturer(item.manufacturer());
      entity.setDescription(item.description());
      entity.setCategory(item.category().name());
      entity.setQuantity(item.quantity());
      entity.setPrice(item.price());
      entity.setSpecifications(item.specifications());
      entity.setActive(item.active());
      entity.setUpdatedAt(item.updatedAt() != null ? item.updatedAt() : Instant.now());
    }
    return toDomain(inventoryRepository.save(entity));
  }

  @Override
  public List<InventoryItem> saveAll(List<InventoryItem> items) {
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    List<InventoryItemEntity> entities = new java.util.ArrayList<>(items.size());
    Map<Integer, SellerEntity> sellerCache = new java.util.HashMap<>();
    List<Integer> existingIds = items.stream().map(InventoryItem::id).filter(java.util.Objects::nonNull).toList();
    Map<Integer, InventoryItemEntity> existingById =
        existingIds.isEmpty()
            ? Map.of()
            : inventoryRepository.findAllById(existingIds).stream()
                .collect(Collectors.toMap(InventoryItemEntity::getId, Function.identity()));

    for (InventoryItem item : items) {
      if (item.id() == null) {
        SellerEntity seller =
            sellerCache.computeIfAbsent(
                item.sellerId(),
                sid ->
                    sellerRepository
                        .findById(sid)
                        .orElseThrow(() -> new NoSuchElementException("Seller not found")));
        entities.add(
            new InventoryItemEntity(
                seller,
                item.partNumber(),
                item.normalizedPartNumber(),
                item.manufacturer(),
                item.description(),
                item.category().name(),
                item.quantity(),
                item.price(),
                item.specifications(),
                item.active(),
                item.updatedAt() != null ? item.updatedAt() : Instant.now()));
      } else {
        InventoryItemEntity entity = existingById.get(item.id());
        if (entity == null) {
          throw new NoSuchElementException("Inventory item not found");
        }
        entity.setPartNumber(item.partNumber());
        entity.setNormalizedPartNumber(item.normalizedPartNumber());
        entity.setManufacturer(item.manufacturer());
        entity.setDescription(item.description());
        entity.setCategory(item.category().name());
        entity.setQuantity(item.quantity());
        entity.setPrice(item.price());
        entity.setSpecifications(item.specifications());
        entity.setActive(item.active());
        entity.setUpdatedAt(item.updatedAt() != null ? item.updatedAt() : Instant.now());
        entities.add(entity);
      }
    }
    return inventoryRepository.saveAll(entities).stream().map(this::toDomain).toList();
  }

  @Override
  public Optional<InventoryItem> findById(int id) {
    return inventoryRepository.findWithSellerById(id).map(this::toDomain);
  }

  @Override
  public Optional<InventoryItem> findBySellerIdAndNormalizedPartNumber(
      int sellerId, String normalizedPartNumber) {
    return inventoryRepository
        .findWithSellerBySellerIdAndNormalizedPartNumber(sellerId, normalizedPartNumber)
        .map(this::toDomain);
  }

  @Override
  public List<InventoryItem> findBySellerIdAndNormalizedPartNumbers(
      int sellerId, Collection<String> normalizedPartNumbers) {
    if (normalizedPartNumbers == null || normalizedPartNumbers.isEmpty()) {
      return List.of();
    }
    return inventoryRepository
        .findBySellerIdAndNormalizedPartNumberIn(sellerId, normalizedPartNumbers)
        .stream()
        .map(this::toDomain)
        .toList();
  }

  @Override
  public List<InventoryItem> findBySellerId(int sellerId, boolean includeInactive) {
    List<InventoryItemEntity> rows =
        includeInactive
            ? inventoryRepository.findBySellerIdOrderByIdAsc(sellerId)
            : inventoryRepository.findBySellerIdAndActiveTrueOrderByIdAsc(sellerId);
    return rows.stream().map(this::toDomain).toList();
  }

  @Override
  public List<InventoryItem> findActiveAvailableByNormalizedPartNumber(
      String normalizedPartNumber) {
    return inventoryRepository
        .findByNormalizedPartNumberAndActiveTrueAndQuantityGreaterThanOrderBySellerKmAscIdAsc(
            normalizedPartNumber, 0)
        .stream()
        .map(this::toDomain)
        .toList();
  }

  @Override
  public List<SearchStock> searchStock(Collection<String> exact, Collection<String> alternatives,
      String category, String brand, String term, int limit) {
    return inventoryRepository.searchStock(exact, alternatives, category, brand, term,
            org.springframework.data.domain.PageRequest.of(0, limit)).stream()
        .map(row -> {
          var s = row.getSeller();
          // Reuse credibility counters without loading each supplier's entire stock.
          var seller = new sos.model.Seller(s.getId(), s.getName(), s.getKind(), s.getKm(),
              s.getHelped(), s.getAsked(), s.getTaken());
          return new SearchStock(toDomain(row), seller);
        }).toList();
  }

  @Override
  public List<InventoryItem> findAllActiveAvailable() {
    return inventoryRepository
        .findByActiveTrueAndQuantityGreaterThanOrderBySellerKmAscIdAsc(0)
        .stream()
        .map(this::toDomain)
        .toList();
  }

  @Override
  public boolean reserveOneUnit(int inventoryItemId, int sellerId, String normalizedPartNumber) {
    return inventoryRepository.reserveOneUnit(
            inventoryItemId, sellerId, normalizedPartNumber, Instant.now())
        == 1;
  }

  private InventoryItem toDomain(InventoryItemEntity entity) {
    String norm =
        entity.getNormalizedPartNumber() != null
            ? entity.getNormalizedPartNumber()
            : InventoryItem.normalizePartNumber(entity.getPartNumber());
    return new InventoryItem(
        entity.getId(),
        entity.getSeller().getId(),
        entity.getSeller().getName(),
        entity.getPartNumber(),
        norm,
        entity.getManufacturer(),
        entity.getDescription(),
        PartCategory.fromStringOrDefault(entity.getCategory()),
        entity.getQuantity(),
        entity.getPrice(),
        Map.copyOf(entity.getSpecifications()),
        entity.isActive(),
        entity.getUpdatedAt());
  }
}
