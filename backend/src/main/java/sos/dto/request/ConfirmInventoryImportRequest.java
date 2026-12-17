package sos.dto.request;

import java.util.List;

/**
 * Request payload to explicitly confirm and commit selected rows of a staged import batch.
 */
public record ConfirmInventoryImportRequest(
    Integer sellerId,
    String conflictPolicy,
    String inactivePolicy,
    Boolean updateMetadataOnConflict,
    Boolean acknowledgeDuplicateFile,
    List<Integer> selectedRowNumbers,
    List<RowOverrideRequest> rowOverrides) {

  public ConfirmInventoryImportRequest(
      Integer sellerId,
      String conflictPolicy,
      String inactivePolicy,
      Boolean updateMetadataOnConflict,
      List<Integer> selectedRowNumbers,
      List<RowOverrideRequest> rowOverrides) {
    this(
        sellerId,
        conflictPolicy,
        inactivePolicy,
        updateMetadataOnConflict,
        false,
        selectedRowNumbers,
        rowOverrides);
  }

  public record RowOverrideRequest(int rowNumber, String action, Boolean updateMetadata) {}
}
