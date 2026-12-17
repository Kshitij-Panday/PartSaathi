package sos.repository.memory;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryRepository;
import sos.repository.SellerRepository;

/**
 * In-memory InventoryRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryInventoryRepository implements InventoryRepository {

  private final Map<Integer, InventoryItem> items = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  public InMemoryInventoryRepository(SellerRepository sellerRepository) {
    Instant now = Instant.now();
    sellerRepository
        .findAll()
        .forEach(
            seller -> {
              for (String part : seller.getStock()) {
                String norm = InventoryItem.normalizePartNumber(part);
                PartCategory cat =
                    norm.contains("BELT") ? PartCategory.BELT : PartCategory.BEARING;
                int id = nextId.getAndIncrement();
                items.put(
                    id,
                    new InventoryItem(
                        id,
                        seller.getId(),
                        seller.getName(),
                        norm,
                        norm,
                        null,
                        null,
                        cat,
                        1,
                        null,
                        Map.of(),
                        true,
                        now));
              }
            });
  }

  @Override
  public synchronized InventoryItem save(InventoryItem item) {
    int id = item.id() != null ? item.id() : nextId.getAndIncrement();
    InventoryItem stored =
        new InventoryItem(
            id,
            item.sellerId(),
            item.sellerName(),
            item.partNumber(),
            item.normalizedPartNumber(),
            item.manufacturer(),
            item.description(),
            item.category(),
            item.quantity(),
            item.price(),
            item.specifications() != null ? Map.copyOf(item.specifications()) : Map.of(),
            item.active(),
            item.updatedAt() != null ? item.updatedAt() : Instant.now());
    items.put(id, stored);
    return stored;
  }

  @Override
  public synchronized List<InventoryItem> saveAll(List<InventoryItem> batch) {
    if (batch == null || batch.isEmpty()) {
      return List.of();
    }
    return batch.stream().map(this::save).toList();
  }

  @Override
  public Optional<InventoryItem> findById(int id) {
    return Optional.ofNullable(items.get(id));
  }

  @Override
  public Optional<InventoryItem> findBySellerIdAndNormalizedPartNumber(
      int sellerId, String normalizedPartNumber) {
    return items.values().stream()
        .filter(
            i ->
                i.sellerId() == sellerId
                    && i.normalizedPartNumber().equals(normalizedPartNumber))
        .findFirst();
  }

  @Override
  public List<InventoryItem> findBySellerIdAndNormalizedPartNumbers(
      int sellerId, Collection<String> normalizedPartNumbers) {
    if (normalizedPartNumbers == null || normalizedPartNumbers.isEmpty()) {
      return List.of();
    }
    Set<String> targets = Set.copyOf(normalizedPartNumbers);
    return items.values().stream()
        .filter(i -> i.sellerId() == sellerId && targets.contains(i.normalizedPartNumber()))
        .toList();
  }

  @Override
  public List<InventoryItem> findBySellerId(int sellerId, boolean includeInactive) {
    return items.values().stream()
        .filter(i -> i.sellerId() == sellerId && (includeInactive || i.active()))
        .sorted(java.util.Comparator.comparingInt(InventoryItem::id))
        .toList();
  }

  @Override
  public List<InventoryItem> findActiveAvailableByNormalizedPartNumber(
      String normalizedPartNumber) {
    return items.values().stream()
        .filter(
            i ->
                i.active()
                    && i.quantity() > 0
                    && i.normalizedPartNumber().equals(normalizedPartNumber))
        .sorted(java.util.Comparator.comparingInt(InventoryItem::id))
        .toList();
  }

  @Override
  public List<InventoryItem> findAllActiveAvailable() {
    return items.values().stream()
        .filter(i -> i.active() && i.quantity() > 0)
        .sorted(java.util.Comparator.comparingInt(InventoryItem::id))
        .toList();
  }

  @Override
  public synchronized boolean reserveOneUnit(
      int inventoryItemId, int sellerId, String normalizedPartNumber) {
    InventoryItem current = items.get(inventoryItemId);
    if (current == null
        || current.sellerId() != sellerId
        || !current.normalizedPartNumber().equals(normalizedPartNumber)
        || !current.active()
        || current.quantity() < 1) {
      return false;
    }
    items.put(
        inventoryItemId,
        new InventoryItem(
            current.id(),
            current.sellerId(),
            current.sellerName(),
            current.partNumber(),
            current.normalizedPartNumber(),
            current.manufacturer(),
            current.description(),
            current.category(),
            current.quantity() - 1,
            current.price(),
            current.specifications(),
            current.active(),
            Instant.now()));
    return true;
  }
}
