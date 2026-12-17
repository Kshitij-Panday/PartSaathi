package sos.model;

import java.util.Map;

/**
 * Domain model representing a single parsed and validated row within an import batch.
 */
public record InventoryImportRow(
    Integer id,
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
    ImportRowPreviewStatus previewStatus,
    ImportRowResolutionStatus resolutionStatus,
    String errorMessage,
    Integer targetInventoryItemId) {

  public boolean isSelectableForCommit() {
    return previewStatus == ImportRowPreviewStatus.VALID_NEW
        || previewStatus == ImportRowPreviewStatus.CONFLICT_EXISTING_ACTIVE
        || previewStatus == ImportRowPreviewStatus.CONFLICT_EXISTING_INACTIVE;
  }
}
