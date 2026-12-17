package sos.repository.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity representing a single staged row within a bulk inventory import batch.
 */
@Entity
@Table(
    name = "inventory_import_rows",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_import_rows_batch_row_num",
            columnNames = {"batch_id", "row_number"}))
public class InventoryImportRowEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "batch_id", nullable = false)
  private InventoryImportBatchEntity batch;

  @Column(name = "row_number", nullable = false)
  private int rowNumber;

  @Column(name = "raw_part_number", length = 160)
  private String rawPartNumber;

  @Column(name = "normalized_part_number", length = 80)
  private String normalizedPartNumber;

  @Column(name = "suggested_part_number", length = 80)
  private String suggestedPartNumber;

  @Column(name = "manufacturer", length = 120)
  private String manufacturer;

  @Column(name = "description", length = 500)
  private String description;

  @Column(name = "category", length = 40)
  private String category;

  @Column(name = "quantity")
  private Integer quantity;

  @Column(name = "price")
  private Double price;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "specifications", columnDefinition = "jsonb")
  private Map<String, String> specifications = new LinkedHashMap<>();

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "raw_row_data", columnDefinition = "jsonb")
  private Map<String, String> rawRowData = new LinkedHashMap<>();

  @Column(name = "preview_status", nullable = false, length = 40)
  private String previewStatus;

  @Column(name = "resolution_status", nullable = false, length = 30)
  private String resolutionStatus;

  @Column(name = "error_message", length = 500)
  private String errorMessage;

  @Column(name = "target_inventory_item_id")
  private Integer targetInventoryItemId;

  protected InventoryImportRowEntity() {}

  public InventoryImportRowEntity(
      InventoryImportBatchEntity batch,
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
      Integer targetInventoryItemId) {
    this.batch = batch;
    this.rowNumber = rowNumber;
    this.rawPartNumber = rawPartNumber;
    this.normalizedPartNumber = normalizedPartNumber;
    this.suggestedPartNumber = suggestedPartNumber;
    this.manufacturer = manufacturer;
    this.description = description;
    this.category = category;
    this.quantity = quantity;
    this.price = price;
    this.specifications =
        specifications != null ? new LinkedHashMap<>(specifications) : new LinkedHashMap<>();
    this.rawRowData = rawRowData != null ? new LinkedHashMap<>(rawRowData) : new LinkedHashMap<>();
    this.previewStatus = previewStatus;
    this.resolutionStatus = resolutionStatus;
    this.errorMessage = errorMessage;
    this.targetInventoryItemId = targetInventoryItemId;
  }

  public Integer getId() {
    return id;
  }

  public InventoryImportBatchEntity getBatch() {
    return batch;
  }

  public int getRowNumber() {
    return rowNumber;
  }

  public String getRawPartNumber() {
    return rawPartNumber;
  }

  public String getNormalizedPartNumber() {
    return normalizedPartNumber;
  }

  public String getSuggestedPartNumber() {
    return suggestedPartNumber;
  }

  public String getManufacturer() {
    return manufacturer;
  }

  public String getDescription() {
    return description;
  }

  public String getCategory() {
    return category;
  }

  public Integer getQuantity() {
    return quantity;
  }

  public Double getPrice() {
    return price;
  }

  public Map<String, String> getSpecifications() {
    return specifications == null ? Map.of() : specifications;
  }

  public Map<String, String> getRawRowData() {
    return rawRowData == null ? Map.of() : rawRowData;
  }

  public String getPreviewStatus() {
    return previewStatus;
  }

  public String getResolutionStatus() {
    return resolutionStatus;
  }

  public void setResolutionStatus(String resolutionStatus) {
    this.resolutionStatus = resolutionStatus;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public void setErrorMessage(String errorMessage) {
    this.errorMessage = errorMessage;
  }

  public Integer getTargetInventoryItemId() {
    return targetInventoryItemId;
  }

  public void setTargetInventoryItemId(Integer targetInventoryItemId) {
    this.targetInventoryItemId = targetInventoryItemId;
  }

  /**
   * Updates mutable staging and resolution fields in place so Hibernate updates existing rows
   * without triggering delete-then-insert unique constraint collisions on (batch_id, row_number).
   */
  public void updateFrom(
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
      Integer targetInventoryItemId) {
    this.rawPartNumber = rawPartNumber;
    this.normalizedPartNumber = normalizedPartNumber;
    this.suggestedPartNumber = suggestedPartNumber;
    this.manufacturer = manufacturer;
    this.description = description;
    this.category = category;
    this.quantity = quantity;
    this.price = price;
    this.specifications =
        specifications != null ? new LinkedHashMap<>(specifications) : new LinkedHashMap<>();
    this.rawRowData = rawRowData != null ? new LinkedHashMap<>(rawRowData) : new LinkedHashMap<>();
    this.previewStatus = previewStatus;
    this.resolutionStatus = resolutionStatus;
    this.errorMessage = errorMessage;
    this.targetInventoryItemId = targetInventoryItemId;
  }
}
