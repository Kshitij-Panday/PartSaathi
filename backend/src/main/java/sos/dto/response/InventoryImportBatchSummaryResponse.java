package sos.dto.response;

import java.time.Instant;

/**
 * Summary entry for a supplier's historical bulk inventory import batches.
 */
public record InventoryImportBatchSummaryResponse(
    int batchId,
    int sellerId,
    String fileName,
    String fileType,
    String fileSha256,
    String status,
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
    Instant confirmedAt) {}
