package sos.repository.jpa;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.ImportBatchStatus;
import sos.model.ImportFileType;
import sos.model.ImportRowPreviewStatus;
import sos.model.ImportRowResolutionStatus;
import sos.model.InventoryImportBatch;
import sos.model.InventoryImportRow;
import sos.repository.InventoryImportRepository;
import sos.repository.jpa.entity.InventoryImportBatchEntity;
import sos.repository.jpa.entity.InventoryImportRowEntity;
import sos.repository.jpa.entity.SellerEntity;

/**
 * PostgreSQL/JPA adapter for InventoryImportRepository.
 */
@Repository
@Profile("!memory")
public class JpaInventoryImportRepository implements InventoryImportRepository {

  private final SpringDataInventoryImportBatchRepository batchRepository;
  private final SpringDataSellerRepository sellerRepository;

  public JpaInventoryImportRepository(
      SpringDataInventoryImportBatchRepository batchRepository,
      SpringDataSellerRepository sellerRepository) {
    this.batchRepository = batchRepository;
    this.sellerRepository = sellerRepository;
  }

  @Override
  public InventoryImportBatch save(InventoryImportBatch batch) {
    InventoryImportBatchEntity entity;
    if (batch.id() == null) {
      SellerEntity seller =
          sellerRepository
              .findById(batch.sellerId())
              .orElseThrow(() -> new NoSuchElementException("Seller not found"));
      entity =
          new InventoryImportBatchEntity(
              seller,
              batch.fileName(),
              batch.fileType().name(),
              batch.fileSha256(),
              batch.status().name(),
              batch.detectedHeaders(),
              batch.columnMapping(),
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
              batch.confirmedAt());
      for (InventoryImportRow row : batch.rows()) {
        entity.getRows().add(toRowEntity(entity, row));
      }
    } else {
      entity =
          batchRepository
              .findWithDetailsById(batch.id())
              .orElseThrow(() -> new NoSuchElementException("Import batch not found"));
      entity.setStatus(batch.status().name());
      entity.setColumnMapping(batch.columnMapping());
      entity.setTotalRows(batch.totalRows());
      entity.setValidNewCount(batch.validNewCount());
      entity.setConflictCount(batch.conflictCount());
      entity.setDuplicateCount(batch.duplicateCount());
      entity.setInvalidCount(batch.invalidCount());
      entity.setInsertedCount(batch.insertedCount());
      entity.setUpdatedCount(batch.updatedCount());
      entity.setSkippedCount(batch.skippedCount());
      entity.setFailedCount(batch.failedCount());
      entity.setConfirmedAt(batch.confirmedAt());

      java.util.Map<Integer, InventoryImportRowEntity> existingByRowNumber =
          new java.util.LinkedHashMap<>();
      for (InventoryImportRowEntity existingRow : entity.getRows()) {
        existingByRowNumber.put(existingRow.getRowNumber(), existingRow);
      }
      java.util.Set<Integer> incomingRowNumbers = new java.util.HashSet<>();
      for (InventoryImportRow row : batch.rows()) {
        incomingRowNumbers.add(row.rowNumber());
        InventoryImportRowEntity target = existingByRowNumber.get(row.rowNumber());
        if (target != null) {
          target.updateFrom(
              row.rawPartNumber(),
              row.normalizedPartNumber(),
              row.suggestedPartNumber(),
              row.manufacturer(),
              row.description(),
              row.category(),
              row.quantity(),
              row.price(),
              row.specifications(),
              row.rawRowData(),
              row.previewStatus().name(),
              row.resolutionStatus().name(),
              row.errorMessage(),
              row.targetInventoryItemId());
        } else {
          entity.getRows().add(toRowEntity(entity, row));
        }
      }
      entity.getRows().removeIf(r -> !incomingRowNumbers.contains(r.getRowNumber()));
    }

    InventoryImportBatchEntity saved = batchRepository.save(entity);
    return toDomain(saved, true);
  }

  private InventoryImportRowEntity toRowEntity(
      InventoryImportBatchEntity batchEntity, InventoryImportRow row) {
    return new InventoryImportRowEntity(
        batchEntity,
        row.rowNumber(),
        row.rawPartNumber(),
        row.normalizedPartNumber(),
        row.suggestedPartNumber(),
        row.manufacturer(),
        row.description(),
        row.category(),
        row.quantity(),
        row.price(),
        row.specifications(),
        row.rawRowData(),
        row.previewStatus().name(),
        row.resolutionStatus().name(),
        row.errorMessage(),
        row.targetInventoryItemId());
  }

  @Override
  public Optional<InventoryImportBatch> findById(int batchId) {
    return batchRepository.findWithDetailsById(batchId).map(entity -> toDomain(entity, true));
  }

  @Override
  public List<InventoryImportBatch> findSummariesBySellerId(int sellerId) {
    return batchRepository.findBySellerIdOrderByCreatedAtDescIdDesc(sellerId).stream()
        .map(entity -> toDomain(entity, false))
        .toList();
  }

  @Override
  public Optional<InventoryImportBatch> findLatestCommittedBySellerIdAndFileSha256(
      int sellerId, String fileSha256) {
    return batchRepository
        .findFirstBySellerIdAndFileSha256AndStatusOrderByConfirmedAtDescIdDesc(
            sellerId, fileSha256, ImportBatchStatus.COMMITTED.name())
        .map(entity -> toDomain(entity, false));
  }

  @Override
  public boolean claimBatchForCommit(int batchId) {
    return batchRepository.claimBatchForCommit(batchId) == 1;
  }

  private InventoryImportBatch toDomain(InventoryImportBatchEntity entity, boolean includeRows) {
    List<InventoryImportRow> rows =
        includeRows
            ? entity.getRows().stream().map(this::toRowDomain).toList()
            : List.of();
    return new InventoryImportBatch(
        entity.getId(),
        entity.getSeller().getId(),
        entity.getSeller().getName(),
        entity.getFileName(),
        ImportFileType.valueOf(entity.getFileType()),
        entity.getFileSha256(),
        ImportBatchStatus.valueOf(entity.getStatus()),
        List.copyOf(entity.getDetectedHeaders()),
        java.util.Map.copyOf(entity.getColumnMapping()),
        entity.getTotalRows(),
        entity.getValidNewCount(),
        entity.getConflictCount(),
        entity.getDuplicateCount(),
        entity.getInvalidCount(),
        entity.getInsertedCount(),
        entity.getUpdatedCount(),
        entity.getSkippedCount(),
        entity.getFailedCount(),
        entity.getCreatedAt(),
        entity.getConfirmedAt(),
        rows);
  }

  private InventoryImportRow toRowDomain(InventoryImportRowEntity row) {
    return new InventoryImportRow(
        row.getId(),
        row.getRowNumber(),
        row.getRawPartNumber(),
        row.getNormalizedPartNumber(),
        row.getSuggestedPartNumber(),
        row.getManufacturer(),
        row.getDescription(),
        row.getCategory(),
        row.getQuantity(),
        row.getPrice(),
        java.util.Map.copyOf(row.getSpecifications()),
        java.util.Map.copyOf(row.getRawRowData()),
        ImportRowPreviewStatus.valueOf(row.getPreviewStatus()),
        ImportRowResolutionStatus.valueOf(row.getResolutionStatus()),
        row.getErrorMessage(),
        row.getTargetInventoryItemId());
  }
}
