package sos.controller;

import sos.auth.Access;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sos.dto.request.ConfirmInventoryImportRequest;
import sos.dto.request.RemapImportColumnsRequest;
import sos.dto.response.InventoryImportBatchSummaryResponse;
import sos.dto.response.InventoryImportCommitResponse;
import sos.dto.response.InventoryImportPreviewResponse;
import sos.service.importing.InventoryImportService;

/**
 * REST controller exposing staged CSV/Excel bulk inventory onboarding, preview/remapping,
 * explicit confirmation, cancellation, and import history.
 */
@RestController
@RequestMapping("/inventory/import")
public class InventoryImportController {

  private final InventoryImportService importService;
  private final Access access;
  private final ObjectMapper objectMapper;

  public InventoryImportController(
      InventoryImportService importService, ObjectMapper objectMapper, Access access) {
    this.access = access;
    this.importService = importService;
    this.objectMapper = objectMapper;
  }

  @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public InventoryImportPreviewResponse previewImport(
      @RequestParam("sellerId") Integer sellerId,
      @RequestParam("file") MultipartFile file,
      @RequestParam(name = "columnMapping", required = false) String columnMappingJson) {
    access.identity("supplier", sellerId);
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("Uploaded file is empty");
    }
    Map<String, String> overrides = parseColumnMappingJson(columnMappingJson);
    try {
      return importService.createPreview(
          sellerId, file.getOriginalFilename(), file.getBytes(), overrides);
    } catch (IOException ex) {
      throw new IllegalArgumentException("Unable to read uploaded file: " + ex.getMessage());
    }
  }

  @PostMapping("/{batchId}/preview-mapping")
  public InventoryImportPreviewResponse remapBatch(
      @PathVariable("batchId") int batchId, @RequestBody RemapImportColumnsRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Mapping payload is required");
    }
    access.identity("supplier", request.sellerId());
    return importService.remapBatch(batchId, request.sellerId(), request.columnMapping());
  }

  @PostMapping("/{batchId}/confirm")
  public InventoryImportCommitResponse confirmImport(
      @PathVariable("batchId") int batchId, @RequestBody ConfirmInventoryImportRequest request) {
    access.identity("supplier", request.sellerId());
    return importService.confirmImport(batchId, request);
  }

  @PostMapping("/{batchId}/cancel")
  public InventoryImportBatchSummaryResponse cancelBatch(
      @PathVariable("batchId") int batchId, @RequestParam("sellerId") Integer sellerId) {
    access.identity("supplier", sellerId);
    return importService.cancelBatch(batchId, sellerId);
  }

  @GetMapping("/seller/{sellerId}")
  public List<InventoryImportBatchSummaryResponse> getImportHistory(
      @PathVariable("sellerId") Integer sellerId) {
    access.identity("supplier", sellerId);
    return importService.getImportHistory(sellerId);
  }

  @GetMapping("/{batchId}")
  public InventoryImportPreviewResponse getBatchDetails(
      @PathVariable("batchId") int batchId, @RequestParam("sellerId") Integer sellerId) {
    access.identity("supplier", sellerId);
    return importService.getBatchDetails(batchId, sellerId);
  }

  private Map<String, String> parseColumnMappingJson(String json) {
    if (json == null || json.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
    } catch (Exception ex) {
      throw new IllegalArgumentException("Invalid columnMapping JSON format");
    }
  }
}
