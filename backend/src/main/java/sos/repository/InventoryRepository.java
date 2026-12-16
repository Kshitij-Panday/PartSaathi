package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.InventoryItem;

/**
 * Storage-agnostic repository contract for persistent spare-part inventory items.
 */
public interface InventoryRepository {

  InventoryItem save(InventoryItem item);

  Optional<InventoryItem> findById(int id);

  Optional<InventoryItem> findBySellerIdAndNormalizedPartNumber(
      int sellerId, String normalizedPartNumber);

  List<InventoryItem> findBySellerId(int sellerId, boolean includeInactive);

  List<InventoryItem> findActiveAvailableByNormalizedPartNumber(String normalizedPartNumber);

  List<InventoryItem> findAllActiveAvailable();

  /**
   * Atomically decrements quantity by 1 if active and quantity >= 1.
   *
   * @return true if one unit was reserved, false if stock was insufficient or inactive.
   */
  boolean reserveOneUnit(int inventoryItemId);
}
