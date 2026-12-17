package sos.repository.memory;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.ImportBatchStatus;
import sos.model.InventoryImportBatch;
import sos.model.InventoryImportRow;
import sos.repository.InventoryImportRepository;

/**
 * In-memory InventoryImportRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryInventoryImportRepository implements InventoryImportRepository {

  private final Map<Integer, InventoryImportBatch> batches = new ConcurrentHashMap<>();
  private final AtomicInteger nextBatchId = new AtomicInteger(1);
  private final AtomicInteger nextRowId = new AtomicInteger(1);

  @Override
  public synchronized InventoryImportBatch save(InventoryImportBatch batch) {
    int id = batch.id() != null ? batch.id() : nextBatchId.getAndIncrement();
    List<InventoryImportRow> assignedRows =
        batch.rows().stream()
            .map(
                r ->
                    new InventoryImportRow(
                        r.id() != null ? r.id() : nextRowId.getAndIncrement(),
                        r.rowNumber(),
                        r.rawPartNumber(),
                        r.normalizedPartNumber(),
                        r.suggestedPartNumber(),
                        r.manufacturer(),
                        r.description(),
                        r.category(),
                        r.quantity(),
                        r.price(),
                        Map.copyOf(r.specifications()),
                        Map.copyOf(r.rawRowData()),
                        r.previewStatus(),
                        r.resolutionStatus(),
                        r.errorMessage(),
                        r.targetInventoryItemId()))
            .toList();

    InventoryImportBatch stored =
        new InventoryImportBatch(
            id,
            batch.sellerId(),
            batch.sellerName(),
            batch.fileName(),
            batch.fileType(),
            batch.fileSha256(),
            batch.status(),
            List.copyOf(batch.detectedHeaders()),
            Map.copyOf(batch.columnMapping()),
            batch.totalRows(),
            batch.validNewCount(),
            batch.conflictCount(),
            batch.duplicateCount(),
            batch.invalidCount(),
            batch.insertedCount(),
            batch.updatedCount(),
            batch.skippedCount(),
            batch.failedCount(),
            batch.createdAt(),
            batch.confirmedAt(),
            assignedRows);
    batches.put(id, stored);
    return stored;
  }

  @Override
  public Optional<InventoryImportBatch> findById(int batchId) {
    return Optional.ofNullable(batches.get(batchId));
  }

  @Override
  public List<InventoryImportBatch> findSummariesBySellerId(int sellerId) {
    return batches.values().stream()
        .filter(b -> b.sellerId() == sellerId)
        .sorted(
            Comparator.comparing(InventoryImportBatch::createdAt)
                .reversed()
                .thenComparing(InventoryImportBatch::id, Comparator.reverseOrder()))
        .map(
            b ->
                new InventoryImportBatch(
                    b.id(),
                    b.sellerId(),
                    b.sellerName(),
                    b.fileName(),
                    b.fileType(),
                    b.fileSha256(),
                    b.status(),
                    b.detectedHeaders(),
                    b.columnMapping(),
                    b.totalRows(),
                    b.validNewCount(),
                    b.conflictCount(),
                    b.duplicateCount(),
                    b.invalidCount(),
                    b.insertedCount(),
                    b.updatedCount(),
                    b.skippedCount(),
                    b.failedCount(),
                    b.createdAt(),
                    b.confirmedAt(),
                    List.of()))
        .toList();
  }

  @Override
  public Optional<InventoryImportBatch> findLatestCommittedBySellerIdAndFileSha256(
      int sellerId, String fileSha256) {
    return batches.values().stream()
        .filter(
            b ->
                b.sellerId() == sellerId
                    && b.status() == ImportBatchStatus.COMMITTED
                    && b.fileSha256().equals(fileSha256))
        .max(
            Comparator.comparing(
                    InventoryImportBatch::confirmedAt,
                    Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(InventoryImportBatch::id));
  }

  @Override
  public synchronized boolean claimBatchForCommit(int batchId) {
    InventoryImportBatch existing = batches.get(batchId);
    if (existing == null || existing.status() != ImportBatchStatus.PENDING_CONFIRMATION) {
      return false;
    }
    batches.put(
        batchId,
        new InventoryImportBatch(
            existing.id(),
            existing.sellerId(),
            existing.sellerName(),
            existing.fileName(),
            existing.fileType(),
            existing.fileSha256(),
            ImportBatchStatus.COMMITTING,
            existing.detectedHeaders(),
            existing.columnMapping(),
            existing.totalRows(),
            existing.validNewCount(),
            existing.conflictCount(),
            existing.duplicateCount(),
            existing.invalidCount(),
            existing.insertedCount(),
            existing.updatedCount(),
            existing.skippedCount(),
            existing.failedCount(),
            existing.createdAt(),
            existing.confirmedAt(),
            existing.rows()));
    return true;
  }
}
