package sos.controller;

import sos.auth.Access;
import sos.service.search.PartSearchService;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sos.dto.request.CreateInventoryRequest;
import sos.dto.request.UpdateInventoryRequest;
import sos.dto.response.InventoryAlternativesResponse;
import sos.dto.response.InventoryItemResponse;
import sos.service.AlternativeDiscoveryService;
import sos.service.InventoryService;

/**
 * REST controller exposing persistent spare-part inventory CRUD, exact search, and alternative discovery.
 */
@RestController
@RequestMapping("/inventory")
public class InventoryController {
  private final Access access;
  private final PartSearchService partSearch;

  private final InventoryService inventoryService;
  private final AlternativeDiscoveryService alternativeDiscoveryService;

  public InventoryController(Access access, PartSearchService partSearch,
      InventoryService inventoryService,
      AlternativeDiscoveryService alternativeDiscoveryService) {
    this.access = access;
    this.partSearch = partSearch;
    this.inventoryService = inventoryService;
    this.alternativeDiscoveryService = alternativeDiscoveryService;
  }

  @PostMapping
  public ResponseEntity<InventoryItemResponse> createItem(
      @RequestBody CreateInventoryRequest request) {
    access.identity("supplier", request.sellerId());
    return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.createItem(request));
  }

  @GetMapping("/seller/{sellerId}")
  public List<InventoryItemResponse> getSellerInventory(
      @PathVariable("sellerId") int sellerId,
      @RequestParam(name = "includeInactive", defaultValue = "false") boolean includeInactive) {
    access.identity("supplier", sellerId);
    return inventoryService.getSellerInventory(sellerId, includeInactive);
  }

  @PostMapping("/search")
  public PartSearchService.Response search(@RequestBody PartSearchService.Query request) {
    return partSearch.search(request);
  }

  @GetMapping("/search")
  public List<InventoryItemResponse> searchAvailableInventory(
      @RequestParam("partNumber") String partNumber) {
    return inventoryService.searchAvailableInventory(partNumber);
  }

  @GetMapping("/alternatives")
  public InventoryAlternativesResponse getAlternatives(
      @RequestParam("partNumber") String partNumber) {
    return alternativeDiscoveryService.getInventoryAlternatives(partNumber);
  }

  @GetMapping("/{id}")
  public InventoryItemResponse getItemById(@PathVariable("id") int id) {
    var item = inventoryService.getItemById(id);
    access.identity("supplier", item.sellerId());
    return item;
  }

  @PatchMapping("/{id}")
  public InventoryItemResponse updateItem(
      @PathVariable("id") int id, @RequestBody UpdateInventoryRequest request) {
    getItemById(id);
    return inventoryService.updateItem(id, request);
  }

  @DeleteMapping("/{id}")
  public InventoryItemResponse deactivateItem(@PathVariable("id") int id) {
    getItemById(id);
    return inventoryService.deactivateItem(id);
  }
}
