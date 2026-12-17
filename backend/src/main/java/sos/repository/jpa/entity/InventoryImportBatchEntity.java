package sos.repository.jpa.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity representing a bulk CSV/Excel inventory import batch and its traceability metadata.
 */
@Entity
@Table(name = "inventory_import_batches")
public class InventoryImportBatchEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(name = "file_name", nullable = false, length = 255)
  private String fileName;

  @Column(name = "file_type", nullable = false, length = 20)
  private String fileType;

  @Column(name = "file_sha256", nullable = false, length = 64)
  private String fileSha256;

  @Column(name = "status", nullable = false, length = 30)
  private String status;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "detected_headers", columnDefinition = "jsonb")
  private List<String> detectedHeaders = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "column_mapping", columnDefinition = "jsonb")
  private Map<String, String> columnMapping = new LinkedHashMap<>();

  @Column(name = "total_rows", nullable = false)
  private int totalRows;

  @Column(name = "valid_new_count", nullable = false)
  private int validNewCount;

  @Column(name = "conflict_count", nullable = false)
  private int conflictCount;

  @Column(name = "duplicate_count", nullable = false)
  private int duplicateCount;

  @Column(name = "invalid_count", nullable = false)
  private int invalidCount;

  @Column(name = "inserted_count", nullable = false)
  private int insertedCount;

  @Column(name = "updated_count", nullable = false)
  private int updatedCount;

  @Column(name = "skipped_count", nullable = false)
  private int skippedCount;

  @Column(name = "failed_count", nullable = false)
  private int failedCount;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "confirmed_at")
  private Instant confirmedAt;

  @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("rowNumber ASC")
  private List<InventoryImportRowEntity> rows = new ArrayList<>();

  protected InventoryImportBatchEntity() {}

  public InventoryImportBatchEntity(
      SellerEntity seller,
      String fileName,
      String fileType,
      String fileSha256,
      String status,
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
      Instant confirmedAt) {
    this.seller = seller;
    this.fileName = fileName;
    this.fileType = fileType;
    this.fileSha256 = fileSha256;
    this.status = status;
    this.detectedHeaders =
        detectedHeaders != null ? new ArrayList<>(detectedHeaders) : new ArrayList<>();
    this.columnMapping =
        columnMapping != null ? new LinkedHashMap<>(columnMapping) : new LinkedHashMap<>();
    this.totalRows = totalRows;
    this.validNewCount = validNewCount;
    this.conflictCount = conflictCount;
    this.duplicateCount = duplicateCount;
    this.invalidCount = invalidCount;
    this.insertedCount = insertedCount;
    this.updatedCount = updatedCount;
    this.skippedCount = skippedCount;
    this.failedCount = failedCount;
    this.createdAt = createdAt;
    this.confirmedAt = confirmedAt;
  }

  public Integer getId() {
    return id;
  }

  public SellerEntity getSeller() {
    return seller;
  }

  public String getFileName() {
    return fileName;
  }

  public String getFileType() {
    return fileType;
  }

  public String getFileSha256() {
    return fileSha256;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public List<String> getDetectedHeaders() {
    return detectedHeaders == null ? List.of() : detectedHeaders;
  }

  public Map<String, String> getColumnMapping() {
    return columnMapping == null ? Map.of() : columnMapping;
  }

  public void setColumnMapping(Map<String, String> columnMapping) {
    this.columnMapping =
        columnMapping != null ? new LinkedHashMap<>(columnMapping) : new LinkedHashMap<>();
  }

  public int getTotalRows() {
    return totalRows;
  }

  public void setTotalRows(int totalRows) {
    this.totalRows = totalRows;
  }

  public int getValidNewCount() {
    return validNewCount;
  }

  public void setValidNewCount(int validNewCount) {
    this.validNewCount = validNewCount;
  }

  public int getConflictCount() {
    return conflictCount;
  }

  public void setConflictCount(int conflictCount) {
    this.conflictCount = conflictCount;
  }

  public int getDuplicateCount() {
    return duplicateCount;
  }

  public void setDuplicateCount(int duplicateCount) {
    this.duplicateCount = duplicateCount;
  }

  public int getInvalidCount() {
    return invalidCount;
  }

  public void setInvalidCount(int invalidCount) {
    this.invalidCount = invalidCount;
  }

  public int getInsertedCount() {
    return insertedCount;
  }

  public void setInsertedCount(int insertedCount) {
    this.insertedCount = insertedCount;
  }

  public int getUpdatedCount() {
    return updatedCount;
  }

  public void setUpdatedCount(int updatedCount) {
    this.updatedCount = updatedCount;
  }

  public int getSkippedCount() {
    return skippedCount;
  }

  public void setSkippedCount(int skippedCount) {
    this.skippedCount = skippedCount;
  }

  public int getFailedCount() {
    return failedCount;
  }

  public void setFailedCount(int failedCount) {
    this.failedCount = failedCount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getConfirmedAt() {
    return confirmedAt;
  }

  public void setConfirmedAt(Instant confirmedAt) {
    this.confirmedAt = confirmedAt;
  }

  public List<InventoryImportRowEntity> getRows() {
    return rows;
  }
}
