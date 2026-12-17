package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.InventoryImportBatch;

/**
 * Storage-agnostic repository contract for staged bulk inventory import batches and history.
 */
public interface InventoryImportRepository {

  InventoryImportBatch save(InventoryImportBatch batch);

  Optional<InventoryImportBatch> findById(int batchId);

  List<InventoryImportBatch> findSummariesBySellerId(int sellerId);

  Optional<InventoryImportBatch> findLatestCommittedBySellerIdAndFileSha256(
      int sellerId, String fileSha256);

  /**
   * Atomically transitions a batch from PENDING_CONFIRMATION to COMMITTING.
   *
   * @return true if this call claimed the batch for commit, false if already committing/committed/cancelled.
   */
  boolean claimBatchForCommit(int batchId);
}
