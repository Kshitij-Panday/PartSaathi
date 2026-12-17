package sos.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Domain model representing a bulk inventory import batch with full traceability and row outcomes.
 */
public record InventoryImportBatch(
    Integer id,
    int sellerId,
    String sellerName,
    String fileName,
    ImportFileType fileType,
    String fileSha256,
    ImportBatchStatus status,
    List<String> detectedHeaders,
    Map<String, String> columnMapping,
    int totalRows,
    int validNewCount,
    int conflictCount,
    int duplicateCount,
    int invalidCount,
    int insertedCount,
    int updatedCount,
    int skippedCount,
    int failedCount,
    Instant createdAt,
    Instant confirmedAt,
    List<InventoryImportRow> rows) {}
