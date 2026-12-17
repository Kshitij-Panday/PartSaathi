package sos.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * Result returned after committing (or idempotently re-confirming) a bulk inventory import batch.
 */
public record InventoryImportCommitResponse(
    int batchId,
    int sellerId,
    String fileName,
    String fileSha256,
    String status,
    int insertedCount,
    int updatedCount,
    int skippedCount,
    int failedCount,
    Instant confirmedAt,
    List<ImportCommittedRowResponse> rows) {

  public record ImportCommittedRowResponse(
      int rowNumber,
      String rawPartNumber,
      String normalizedPartNumber,
      String previewStatus,
      String resolutionStatus,
      String errorMessage,
      Integer targetInventoryItemId) {}
}
