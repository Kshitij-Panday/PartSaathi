package sos.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Full staged preview and traceability view for a bulk inventory import batch.
 */
public record InventoryImportPreviewResponse(
    int batchId,
    int sellerId,
    String sellerName,
    String fileName,
    String fileType,
    String fileSha256,
    String status,
    boolean duplicateFileDetected,
    Integer duplicateOfBatchId,
    String duplicateFileWarning,
    List<String> detectedHeaders,
    Map<String, String> columnMapping,
    ImportSummaryCounts summary,
    Instant createdAt,
    Instant confirmedAt,
    List<ImportPreviewRowResponse> rows) {

  public record ImportSummaryCounts(
      int totalRows,
      int validNewCount,
      int conflictCount,
      int duplicateCount,
      int invalidCount,
      int insertedCount,
      int updatedCount,
      int skippedCount,
      int failedCount) {}

  public record ExistingInventorySnapshot(
      int id,
      int quantity,
      Double price,
      String manufacturer,
      String description,
      String category,
      boolean active,
      String stockStatus) {}

  public record ImportPreviewRowResponse(
      int rowNumber,
      String rawPartNumber,
      String normalizedPartNumber,
      String suggestedPartNumber,
      String manufacturer,
      String description,
      String category,
      Integer quantity,
      Double price,
      Map<String, String> specifications,
      Map<String, String> rawRowData,
      String previewStatus,
      String resolutionStatus,
      String errorMessage,
      ExistingInventorySnapshot existingItem) {}
}
