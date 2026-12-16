package sos.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.dto.request.CreateInventoryRequest;
import sos.dto.request.UpdateInventoryRequest;
import sos.dto.response.InventoryItemResponse;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryRepository;
import sos.repository.SellerRepository;

/**
 * Storage-agnostic service managing persistent supplier inventory items and availability search.
 */
@Service
public class InventoryService {

  private final InventoryRepository inventoryRepository;
  private final SellerRepository sellerRepository;

  public InventoryService(
      InventoryRepository inventoryRepository, SellerRepository sellerRepository) {
    this.inventoryRepository = inventoryRepository;
    this.sellerRepository = sellerRepository;
  }

  @Transactional
  public InventoryItemResponse createItem(CreateInventoryRequest request) {
    if (request == null || request.sellerId() == null || request.sellerId() <= 0) {
      throw new IllegalArgumentException("sellerId must be a positive integer");
    }
    if (!sellerRepository.existsById(request.sellerId())) {
      throw new NoSuchElementException("Seller not found");
    }
    if (request.partNumber() == null || request.partNumber().isBlank()) {
      throw new IllegalArgumentException("partNumber is required");
    }
    if (request.quantity() == null || request.quantity() < 0) {
      throw new IllegalArgumentException("quantity must be zero or greater");
    }
    if (request.price() != null && request.price() < 0) {
      throw new IllegalArgumentException("price cannot be negative");
    }

    PartCategory category = PartCategory.fromStringOrDefault(request.category());
    String trimmedPart = request.partNumber().trim();
    String normalizedPart = InventoryItem.normalizePartNumber(trimmedPart);

    Optional<InventoryItem> existingOpt =
        inventoryRepository.findBySellerIdAndNormalizedPartNumber(
            request.sellerId(), normalizedPart);
    if (existingOpt.isPresent()) {
      InventoryItem existing = existingOpt.get();
      if (existing.active()) {
        throw new IllegalStateException(
            "Seller already has an active inventory item for part " + normalizedPart);
      }
      throw new IllegalStateException(
          "Inventory item #"
              + existing.id()
              + " already exists as inactive for part "
              + normalizedPart
              + ". Reactivate it via PATCH /inventory/"
              + existing.id());
    }

    InventoryItem created =
        inventoryRepository.save(
            new InventoryItem(
                null,
                request.sellerId(),
                null,
                trimmedPart,
                normalizedPart,
                normalizeOptionalText(request.manufacturer()),
                normalizeOptionalText(request.description()),
                category,
                request.quantity(),
                request.price(),
                sanitizeSpecifications(request.specifications()),
                true,
                Instant.now()));
    return toResponse(created, false);
  }

  @Transactional(readOnly = true)
  public List<InventoryItemResponse> getSellerInventory(int sellerId, boolean includeInactive) {
    if (!sellerRepository.existsById(sellerId)) {
      throw new NoSuchElementException("Seller not found");
    }
    return inventoryRepository.findBySellerId(sellerId, includeInactive).stream()
        .map(item -> toResponse(item, false))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<InventoryItemResponse> searchAvailableInventory(String partNumber) {
    if (partNumber == null || partNumber.isBlank()) {
      throw new IllegalArgumentException("partNumber query parameter is required");
    }
    String normalized = InventoryItem.normalizePartNumber(partNumber);
    return inventoryRepository.findActiveAvailableByNormalizedPartNumber(normalized).stream()
        .map(item -> toResponse(item, true))
        .toList();
  }

  @Transactional(readOnly = true)
  public InventoryItemResponse getItemById(int id) {
    InventoryItem item =
        inventoryRepository
            .findById(id)
            .orElseThrow(() -> new NoSuchElementException("Inventory item not found"));
    return toResponse(item, false);
  }

  @Transactional
  public InventoryItemResponse updateItem(int id, UpdateInventoryRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body is required");
    }
    InventoryItem existing =
        inventoryRepository
            .findById(id)
            .orElseThrow(() -> new NoSuchElementException("Inventory item not found"));

    String partNumber = existing.partNumber();
    String normalizedPart = existing.normalizedPartNumber();
    if (request.partNumber() != null) {
      if (request.partNumber().isBlank()) {
        throw new IllegalArgumentException("partNumber cannot be blank");
      }
      partNumber = request.partNumber().trim();
      normalizedPart = InventoryItem.normalizePartNumber(partNumber);
      if (!normalizedPart.equals(existing.normalizedPartNumber())) {
        Optional<InventoryItem> duplicate =
            inventoryRepository.findBySellerIdAndNormalizedPartNumber(
                existing.sellerId(), normalizedPart);
        if (duplicate.isPresent() && !duplicate.get().id().equals(id)) {
          throw new IllegalStateException(
              "Seller already has an inventory item for part " + normalizedPart);
        }
      }
    }

    int quantity = existing.quantity();
    if (request.quantity() != null) {
      if (request.quantity() < 0) {
        throw new IllegalArgumentException("quantity must be zero or greater");
      }
      quantity = request.quantity();
    }

    Double price = existing.price();
    if (request.price() != null) {
      if (request.price() < 0) {
        throw new IllegalArgumentException("price cannot be negative");
      }
      price = request.price();
    }

    PartCategory category =
        request.category() != null
            ? PartCategory.fromStringOrDefault(request.category())
            : existing.category();

    String manufacturer =
        request.manufacturer() != null
            ? normalizeOptionalText(request.manufacturer())
            : existing.manufacturer();

    String description =
        request.description() != null
            ? normalizeOptionalText(request.description())
            : existing.description();

    Map<String, String> specs =
        request.specifications() != null
            ? sanitizeSpecifications(request.specifications())
            : existing.specifications();

    boolean active = request.active() != null ? request.active() : existing.active();

    InventoryItem updated =
        inventoryRepository.save(
            new InventoryItem(
                existing.id(),
                existing.sellerId(),
                existing.sellerName(),
                partNumber,
                normalizedPart,
                manufacturer,
                description,
                category,
                quantity,
                price,
                specs,
                active,
                Instant.now()));
    return toResponse(updated, false);
  }

  @Transactional
  public InventoryItemResponse deactivateItem(int id) {
    InventoryItem existing =
        inventoryRepository
            .findById(id)
            .orElseThrow(() -> new NoSuchElementException("Inventory item not found"));

    if (!existing.active()) {
      return toResponse(existing, false);
    }

    InventoryItem deactivated =
        inventoryRepository.save(
            new InventoryItem(
                existing.id(),
                existing.sellerId(),
                existing.sellerName(),
                existing.partNumber(),
                existing.normalizedPartNumber(),
                existing.manufacturer(),
                existing.description(),
                existing.category(),
                existing.quantity(),
                existing.price(),
                existing.specifications(),
                false,
                Instant.now()));
    return toResponse(deactivated, false);
  }

  private InventoryItemResponse toResponse(InventoryItem item, boolean maskSellerName) {
    String sellerName =
        maskSellerName || item.sellerName() == null
            ? "Seller " + item.sellerId()
            : item.sellerName();
    return new InventoryItemResponse(
        item.id(),
        item.sellerId(),
        sellerName,
        item.partNumber(),
        item.normalizedPartNumber(),
        item.manufacturer(),
        item.description(),
        item.category().name(),
        item.quantity(),
        item.price(),
        item.specifications(),
        item.active(),
        item.stockStatus(),
        item.updatedAt());
  }

  private String normalizeOptionalText(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return raw.trim();
  }

  private Map<String, String> sanitizeSpecifications(Map<String, String> input) {
    if (input == null || input.isEmpty()) {
      return Map.of();
    }
    Map<String, String> cleaned = new LinkedHashMap<>();
    input.forEach(
        (key, value) -> {
          if (key != null && !key.isBlank() && value != null && !value.isBlank()) {
            cleaned.put(key.trim(), value.trim());
          }
        });
    return Map.copyOf(cleaned);
  }
}
