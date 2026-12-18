package sos.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import sos.model.InventoryItem;
import sos.model.Match;

/**
 * Storage-agnostic repository contract for persistent spare-part inventory items.
 */
public interface InventoryRepository {

  InventoryItem save(InventoryItem item);

  List<InventoryItem> saveAll(List<InventoryItem> items);

  Optional<InventoryItem> findById(int id);

  Optional<InventoryItem> findBySellerIdAndNormalizedPartNumber(
      int sellerId, String normalizedPartNumber);

  List<InventoryItem> findBySellerIdAndNormalizedPartNumbers(
      int sellerId, Collection<String> normalizedPartNumbers);

  List<InventoryItem> findBySellerId(int sellerId, boolean includeInactive);

  List<InventoryItem> findActiveAvailableByNormalizedPartNumber(String normalizedPartNumber);

  List<InventoryItem> findAllActiveAvailable();

  record SearchStock(InventoryItem item, sos.model.Seller seller) {}

  List<SearchStock> searchStock(Collection<String> exact, Collection<String> alternatives,
      String category, String brand, String term, int limit);

  /**
   * Atomically decrements quantity by 1 if active, matches seller and normalized part, and
   * quantity >= 1.
   *
   * @return true if one unit was reserved, false if stock was insufficient, inactive, or
   *     mismatched.
   */
  boolean reserveOneUnit(int inventoryItemId, int sellerId, String normalizedPartNumber);

  /** Only repair offers may be accepted without a specific inventory match. */
  default void reserveMatchedUnit(Match match) throws IllegalStateException {
    if (match.id() == null || match.inventoryItemId() == null
        || match.matchedPartNumber() == null || match.matchedPartNumber().isBlank()) {
      throw new IllegalStateException("Incomplete stock-backed match");
    }
    if (!reserveOneUnit(match.inventoryItemId(), match.sellerId(), match.matchedPartNumber())) {
      throw new IllegalStateException("Matched stock is unavailable or has changed");
    }
  }
}
