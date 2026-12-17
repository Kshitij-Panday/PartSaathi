package sos.service.importing;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.dto.request.ConfirmInventoryImportRequest;
import sos.dto.request.ConfirmInventoryImportRequest.RowOverrideRequest;
import sos.dto.response.InventoryImportBatchSummaryResponse;
import sos.dto.response.InventoryImportCommitResponse;
import sos.dto.response.InventoryImportPreviewResponse;
import sos.dto.response.InventoryImportPreviewResponse.ExistingInventorySnapshot;
import sos.dto.response.InventoryImportPreviewResponse.ImportPreviewRowResponse;
import sos.dto.response.InventoryImportPreviewResponse.ImportSummaryCounts;
import sos.model.ImportBatchStatus;
import sos.model.ImportConflictPolicy;
import sos.model.ImportInactivePolicy;
import sos.model.ImportRowPreviewStatus;
import sos.model.ImportRowResolutionStatus;
import sos.model.InventoryImportBatch;
import sos.model.InventoryImportRow;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryImportRepository;
import sos.repository.InventoryRepository;
import sos.service.SupplierIdentityResolver;
import sos.service.importing.InventoryFileParser.ParsedImportFile;
import sos.service.importing.InventoryFileParser.ParsedRow;
import sos.service.part.PartExtractionResult;
import sos.service.part.PartNumberExtractor;

/**
 * Orchestrates staged bulk inventory onboarding: CSV/XLSX parsing, column mapping, deterministic
 * validation, conflict detection, user confirmation, atomic commit, and import history.
 */
@Service
public class InventoryImportService {

  private final InventoryFileParser fileParser;
  private final ImportHeaderMapper headerMapper;
  private final InventoryImportRepository importRepository;
  private final InventoryRepository inventoryRepository;
  private final SupplierIdentityResolver supplierIdentityResolver;
  private final PartNumberExtractor partNumberExtractor;
  private final ObjectMapper objectMapper;

  public InventoryImportService(
      InventoryFileParser fileParser,
      ImportHeaderMapper headerMapper,
      InventoryImportRepository importRepository,
      InventoryRepository inventoryRepository,
      SupplierIdentityResolver supplierIdentityResolver,
      PartNumberExtractor partNumberExtractor,
      ObjectMapper objectMapper) {
    this.fileParser = fileParser;
    this.headerMapper = headerMapper;
    this.importRepository = importRepository;
    this.inventoryRepository = inventoryRepository;
    this.supplierIdentityResolver = supplierIdentityResolver;
    this.partNumberExtractor = partNumberExtractor;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public InventoryImportPreviewResponse createPreview(
      Integer requestedSellerId,
      String filename,
      byte[] fileBytes,
      Map<String, String> columnMappingOverrides) {
    int sellerId = supplierIdentityResolver.resolveSupplierId(requestedSellerId);
    ParsedImportFile parsed = fileParser.parse(filename, fileBytes);
    Map<String, String> mapping =
        headerMapper.buildMapping(parsed.headers(), columnMappingOverrides);

    List<InventoryImportRow> evaluatedRows = evaluateRows(sellerId, parsed.rows(), mapping);
    Counts counts = countPreviewRows(evaluatedRows);

    InventoryImportBatch saved =
        importRepository.save(
            new InventoryImportBatch(
                null,
                sellerId,
                null,
                parsed.fileName(),
                parsed.fileType(),
                parsed.sha256Hex(),
                ImportBatchStatus.PENDING_CONFIRMATION,
                parsed.headers(),
                mapping,
                evaluatedRows.size(),
                counts.validNew(),
                counts.conflict(),
                counts.duplicate(),
                counts.invalid(),
                0,
                0,
                0,
                0,
                Instant.now(),
                null,
                evaluatedRows));

    return toPreviewResponse(saved);
  }

  @Transactional
  public InventoryImportPreviewResponse remapBatch(
      int batchId, Integer requestedSellerId, Map<String, String> columnMappingOverrides) {
    int sellerId = supplierIdentityResolver.resolveSupplierId(requestedSellerId);
    InventoryImportBatch batch = findBatchForSellerOrThrow(batchId, sellerId);
    if (batch.status() != ImportBatchStatus.PENDING_CONFIRMATION) {
      throw new IllegalStateException(
          "Only pending import batches can be remapped (current status: " + batch.status() + ")");
    }

    Map<String, String> mapping =
        headerMapper.buildMapping(batch.detectedHeaders(), columnMappingOverrides);

    List<ParsedRow> reconstructed =
        batch.rows().stream()
            .map(r -> new ParsedRow(r.rowNumber(), r.rawRowData(), Map.of()))
            .toList();

    List<InventoryImportRow> reevaluated = evaluateRows(sellerId, reconstructed, mapping);
    Counts counts = countPreviewRows(reevaluated);

    InventoryImportBatch updated =
        importRepository.save(
            new InventoryImportBatch(
                batch.id(),
                batch.sellerId(),
                batch.sellerName(),
                batch.fileName(),
                batch.fileType(),
                batch.fileSha256(),
                ImportBatchStatus.PENDING_CONFIRMATION,
                batch.detectedHeaders(),
                mapping,
                reevaluated.size(),
                counts.validNew(),
                counts.conflict(),
                counts.duplicate(),
                counts.invalid(),
                0,
                0,
                0,
                0,
                batch.createdAt(),
                null,
                reevaluated));

    return toPreviewResponse(updated);
  }

  @Transactional
  public InventoryImportCommitResponse confirmImport(
      int batchId, ConfirmInventoryImportRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Confirmation request body is required");
    }
    int sellerId = supplierIdentityResolver.resolveSupplierId(request.sellerId());
    InventoryImportBatch existing = findBatchForSellerOrThrow(batchId, sellerId);

    if (existing.status() == ImportBatchStatus.COMMITTED) {
      return toCommitResponse(existing);
    }
    if (existing.status() == ImportBatchStatus.CANCELLED) {
      throw new IllegalStateException("Import batch has been cancelled");
    }

    var priorDuplicate =
        importRepository.findLatestCommittedBySellerIdAndFileSha256(
            sellerId, existing.fileSha256());
    if (priorDuplicate.isPresent()
        && !Objects.equals(priorDuplicate.get().id(), existing.id())
        && !Boolean.TRUE.equals(request.acknowledgeDuplicateFile())) {
      throw new IllegalStateException(
          "Duplicate file detected: this file was already committed in import batch #"
              + priorDuplicate.get().id()
              + ". Explicit acknowledgement (acknowledgeDuplicateFile=true) is required to import it again.");
    }

    ImportConflictPolicy defaultConflictPolicy =
        ImportConflictPolicy.fromStringOrDefault(request.conflictPolicy());
    ImportInactivePolicy defaultInactivePolicy =
        ImportInactivePolicy.fromStringOrDefault(request.inactivePolicy());
    boolean defaultUpdateMetadata = Boolean.TRUE.equals(request.updateMetadataOnConflict());

    Map<Integer, RowOverrideRequest> overridesByRow = new HashMap<>();
    if (request.rowOverrides() != null) {
      for (RowOverrideRequest ov : request.rowOverrides()) {
        if (ov != null) {
          overridesByRow.put(ov.rowNumber(), ov);
        }
      }
    }

    Set<Integer> selectedRows = null;
    if (request.selectedRowNumbers() != null && !request.selectedRowNumbers().isEmpty()) {
      selectedRows = new HashSet<>(request.selectedRowNumbers());
      Map<Integer, InventoryImportRow> rowsByNum =
          existing.rows().stream()
              .collect(Collectors.toMap(InventoryImportRow::rowNumber, Function.identity()));
      for (Integer num : selectedRows) {
        InventoryImportRow target = rowsByNum.get(num);
        if (target == null) {
          throw new IllegalArgumentException("Selected row #" + num + " does not exist in batch");
        }
        if (!target.isSelectableForCommit()) {
          throw new IllegalArgumentException(
              "Row #"
                  + target.rowNumber()
                  + " cannot be committed ("
                  + target.previewStatus()
                  + "): "
                  + target.errorMessage());
        }
      }
    }

    boolean claimed = importRepository.claimBatchForCommit(batchId);
    if (!claimed) {
      InventoryImportBatch reloaded = findBatchForSellerOrThrow(batchId, sellerId);
      if (reloaded.status() == ImportBatchStatus.COMMITTED) {
        return toCommitResponse(reloaded);
      }
      throw new IllegalStateException("Import batch confirmation is already in progress");
    }

    // Re-load live DB items for all candidate normalized part numbers inside this transaction.
    Set<String> normParts =
        existing.rows().stream()
            .map(InventoryImportRow::normalizedPartNumber)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, InventoryItem> existingByPart =
        inventoryRepository.findBySellerIdAndNormalizedPartNumbers(sellerId, normParts).stream()
            .collect(
                Collectors.toMap(
                    InventoryItem::normalizedPartNumber, Function.identity(), (a, b) -> a));

    Instant now = Instant.now();
    List<InventoryItem> itemsToSave = new ArrayList<>();
    List<InventoryImportRow> resolvedRows = new ArrayList<>(existing.rows().size());
    Set<String> committedNewParts = new HashSet<>();

    int inserted = 0;
    int updated = 0;
    int skipped = 0;
    int failed = 0;

    for (InventoryImportRow row : existing.rows()) {
      boolean isSelected = selectedRows == null || selectedRows.contains(row.rowNumber());

      if (!row.isSelectableForCommit()) {
        if (selectedRows != null && selectedRows.contains(row.rowNumber())) {
          throw new IllegalArgumentException(
              "Row #"
                  + row.rowNumber()
                  + " cannot be committed ("
                  + row.previewStatus()
                  + "): "
                  + row.errorMessage());
        }
        failed++;
        resolvedRows.add(withResolution(row, ImportRowResolutionStatus.NOT_IMPORTED, row.targetInventoryItemId()));
        continue;
      }

      if (!isSelected) {
        skipped++;
        resolvedRows.add(withResolution(row, ImportRowResolutionStatus.SKIPPED, row.targetInventoryItemId()));
        continue;
      }

      InventoryItem liveItem = existingByPart.get(row.normalizedPartNumber());
      RowOverrideRequest override = overridesByRow.get(row.rowNumber());

      if (liveItem == null) {
        if (!committedNewParts.add(row.normalizedPartNumber())) {
          throw new IllegalStateException(
              "Duplicate normalized part number in selected commit: " + row.normalizedPartNumber());
        }
        InventoryItem newItem =
            new InventoryItem(
                null,
                sellerId,
                existing.sellerName(),
                row.rawPartNumber(),
                row.normalizedPartNumber(),
                row.manufacturer(),
                row.description(),
                PartCategory.fromStringOrDefault(row.category()),
                row.quantity(),
                row.price(),
                row.specifications(),
                true,
                now);
        itemsToSave.add(newItem);
        inserted++;
        resolvedRows.add(withResolution(row, ImportRowResolutionStatus.INSERTED, null));
        continue;
      }

      if (liveItem.active()) {
        ImportConflictPolicy policy =
            override != null && override.action() != null && !override.action().isBlank()
                ? ImportConflictPolicy.fromStringOrDefault(override.action())
                : defaultConflictPolicy;
        boolean updateMeta =
            override != null && override.updateMetadata() != null
                ? override.updateMetadata()
                : defaultUpdateMetadata;

        switch (policy) {
          case SKIP -> {
            skipped++;
            resolvedRows.add(withResolution(row, ImportRowResolutionStatus.SKIPPED, liveItem.id()));
          }
          case ADD_TO_QUANTITY -> {
            int newQty = Math.addExact(liveItem.quantity(), row.quantity());
            InventoryItem updatedItem =
                buildConflictUpdateItem(liveItem, row, newQty, true, updateMeta, now);
            itemsToSave.add(updatedItem);
            existingByPart.put(liveItem.normalizedPartNumber(), updatedItem);
            updated++;
            resolvedRows.add(
                withResolution(row, ImportRowResolutionStatus.UPDATED_ADD, liveItem.id()));
          }
          case REPLACE_QUANTITY -> {
            InventoryItem updatedItem =
                buildConflictUpdateItem(liveItem, row, row.quantity(), true, updateMeta, now);
            itemsToSave.add(updatedItem);
            existingByPart.put(liveItem.normalizedPartNumber(), updatedItem);
            updated++;
            resolvedRows.add(
                withResolution(row, ImportRowResolutionStatus.UPDATED_REPLACE, liveItem.id()));
          }
        }
      } else {
        ImportInactivePolicy policy =
            override != null && override.action() != null && !override.action().isBlank()
                ? ImportInactivePolicy.fromStringOrDefault(override.action())
                : defaultInactivePolicy;
        boolean updateMeta =
            override != null && override.updateMetadata() != null
                ? override.updateMetadata()
                : true;

        if (policy == ImportInactivePolicy.SKIP) {
          skipped++;
          resolvedRows.add(withResolution(row, ImportRowResolutionStatus.SKIPPED, liveItem.id()));
        } else {
          InventoryItem reactivated =
              buildConflictUpdateItem(liveItem, row, row.quantity(), true, updateMeta, now);
          itemsToSave.add(reactivated);
          existingByPart.put(liveItem.normalizedPartNumber(), reactivated);
          updated++;
          resolvedRows.add(
              withResolution(row, ImportRowResolutionStatus.REACTIVATED, liveItem.id()));
        }
      }
    }

    List<InventoryItem> savedItems = inventoryRepository.saveAll(itemsToSave);
    Map<String, Integer> savedIdsByNormPart =
        savedItems.stream()
            .collect(
                Collectors.toMap(
                    InventoryItem::normalizedPartNumber, InventoryItem::id, (a, b) -> b));

    List<InventoryImportRow> finalRows =
        resolvedRows.stream()
            .map(
                r -> {
                  if (r.targetInventoryItemId() == null
                      && r.resolutionStatus() == ImportRowResolutionStatus.INSERTED) {
                    Integer id = savedIdsByNormPart.get(r.normalizedPartNumber());
                    return withResolution(r, r.resolutionStatus(), id);
                  }
                  return r;
                })
            .toList();

    InventoryImportBatch committed =
        importRepository.save(
            new InventoryImportBatch(
                existing.id(),
                existing.sellerId(),
                existing.sellerName(),
                existing.fileName(),
                existing.fileType(),
                existing.fileSha256(),
                ImportBatchStatus.COMMITTED,
                existing.detectedHeaders(),
                existing.columnMapping(),
                existing.totalRows(),
                existing.validNewCount(),
                existing.conflictCount(),
                existing.duplicateCount(),
                existing.invalidCount(),
                inserted,
                updated,
                skipped,
                failed,
                existing.createdAt(),
                now,
                finalRows));

    return toCommitResponse(committed);
  }

  @Transactional
  public InventoryImportBatchSummaryResponse cancelBatch(int batchId, Integer requestedSellerId) {
    int sellerId = supplierIdentityResolver.resolveSupplierId(requestedSellerId);
    InventoryImportBatch existing = findBatchForSellerOrThrow(batchId, sellerId);
    if (existing.status() == ImportBatchStatus.COMMITTED) {
      throw new IllegalStateException("Committed import batches cannot be cancelled");
    }
    if (existing.status() == ImportBatchStatus.CANCELLED) {
      return toSummaryResponse(existing);
    }

    List<InventoryImportRow> cancelledRows =
        existing.rows().stream()
            .map(
                r ->
                    withResolution(
                        r, ImportRowResolutionStatus.NOT_IMPORTED, r.targetInventoryItemId()))
            .toList();

    InventoryImportBatch saved =
        importRepository.save(
            new InventoryImportBatch(
                existing.id(),
                existing.sellerId(),
                existing.sellerName(),
                existing.fileName(),
                existing.fileType(),
                existing.fileSha256(),
                ImportBatchStatus.CANCELLED,
                existing.detectedHeaders(),
                existing.columnMapping(),
                existing.totalRows(),
                existing.validNewCount(),
                existing.conflictCount(),
                existing.duplicateCount(),
                existing.invalidCount(),
                0,
                0,
                0,
                existing.totalRows(),
                existing.createdAt(),
                null,
                cancelledRows));
    return toSummaryResponse(saved);
  }

  @Transactional(readOnly = true)
  public List<InventoryImportBatchSummaryResponse> getImportHistory(Integer requestedSellerId) {
    int sellerId = supplierIdentityResolver.resolveSupplierId(requestedSellerId);
    return importRepository.findSummariesBySellerId(sellerId).stream()
        .map(this::toSummaryResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public InventoryImportPreviewResponse getBatchDetails(int batchId, Integer requestedSellerId) {
    int sellerId = supplierIdentityResolver.resolveSupplierId(requestedSellerId);
    InventoryImportBatch batch = findBatchForSellerOrThrow(batchId, sellerId);
    return toPreviewResponse(batch);
  }

  private InventoryImportBatch findBatchForSellerOrThrow(int batchId, int sellerId) {
    InventoryImportBatch batch =
        importRepository
            .findById(batchId)
            .orElseThrow(() -> new NoSuchElementException("Import batch not found"));
    if (batch.sellerId() != sellerId) {
      throw new NoSuchElementException("Import batch not found");
    }
    return batch;
  }

  private List<InventoryImportRow> evaluateRows(
      int sellerId, List<ParsedRow> parsedRows, Map<String, String> mapping) {
    String partCol = mapping.get(ImportHeaderMapper.FIELD_PART_NUMBER);
    String descCol = mapping.get(ImportHeaderMapper.FIELD_DESCRIPTION);
    String mfrCol = mapping.get(ImportHeaderMapper.FIELD_MANUFACTURER);
    String qtyCol = mapping.get(ImportHeaderMapper.FIELD_QUANTITY);
    String priceCol = mapping.get(ImportHeaderMapper.FIELD_PRICE);
    String catCol = mapping.get(ImportHeaderMapper.FIELD_CATEGORY);
    String specCol = mapping.get(ImportHeaderMapper.FIELD_SPECIFICATIONS);

    List<String> extraSpecTargets =
        mapping.entrySet().stream()
            .filter(e -> e.getKey().startsWith(ImportHeaderMapper.SPEC_PREFIX))
            .map(Map.Entry::getKey)
            .toList();

    // First pass: parse fields and gather normalized part numbers for batch DB lookup.
    List<IntermediateRow> intermediate = new ArrayList<>(parsedRows.size());
    Set<String> allNormParts = new LinkedHashSet<>();

    for (ParsedRow pr : parsedRows) {
      Map<String, String> cells = pr.cellsByHeader();
      String rawPart = partCol != null ? safeValue(cells.get(partCol)) : "";
      String description = descCol != null ? nullableText(cells.get(descCol)) : null;
      String manufacturer = mfrCol != null ? nullableText(cells.get(mfrCol)) : null;
      String rawQty = qtyCol != null ? safeValue(cells.get(qtyCol)) : "";
      String rawPrice = priceCol != null ? safeValue(cells.get(priceCol)) : "";
      String rawCategory = catCol != null ? safeValue(cells.get(catCol)) : "";
      String rawSpecs = specCol != null ? safeValue(cells.get(specCol)) : "";

      String partAmbiguity =
          partCol != null ? pr.ambiguityWarnings().get(partCol) : null;
      if (partAmbiguity == null
          && !rawPart.isEmpty()
          && (rawPart.matches("^-?\\d+(?:\\.\\d+)?[Ee][+-]?\\d+$")
              || rawPart.matches("^-?\\d+\\.0+$"))) {
        partAmbiguity =
            "Ambiguous numeric/scientific part number ('"
                + rawPart
                + "'); verify part number manually";
      }

      Map<String, String> specs = parseSpecifications(rawSpecs);
      for (String specTarget : extraSpecTargets) {
        String sourceHeader = mapping.get(specTarget);
        String attrName = specTarget.substring(ImportHeaderMapper.SPEC_PREFIX.length()).trim();
        String val = nullableText(cells.get(sourceHeader));
        if (!attrName.isEmpty() && val != null) {
          specs.put(attrName, val);
        }
      }

      List<String> errors = new ArrayList<>();
      boolean needsReview = false;

      if (partAmbiguity != null) {
        needsReview = true;
        errors.add(partAmbiguity);
      }

      String normalizedPart = null;
      String suggestedPart = null;
      if (rawPart.isEmpty()) {
        errors.add(
            partCol == null
                ? "Part number column is not mapped"
                : "Missing part number");
        if (description != null) {
          PartExtractionResult extracted = partNumberExtractor.extract(description);
          if (extracted.hasIdentifiedPart()) {
            suggestedPart = extracted.primaryPart();
          }
        }
      } else {
        if (rawPart.length() > 80) {
          errors.add("Part number exceeds 80 characters");
        } else {
          normalizedPart = InventoryItem.normalizePartNumber(rawPart);
          allNormParts.add(normalizedPart);
        }
      }

      Integer quantity = null;
      if (rawQty.isEmpty()) {
        errors.add(
            qtyCol == null ? "Quantity column is not mapped" : "Missing quantity");
      } else {
        try {
          quantity = parseNonNegativeInteger(rawQty);
        } catch (IllegalArgumentException ex) {
          errors.add(ex.getMessage());
        }
      }

      Double price = null;
      if (!rawPrice.isEmpty()) {
        try {
          price = parseNonNegativePrice(rawPrice);
        } catch (IllegalArgumentException ex) {
          errors.add(ex.getMessage());
        }
      }

      String category = "OTHER";
      if (!rawCategory.isEmpty()) {
        try {
          category = PartCategory.fromStringOrDefault(rawCategory).name();
        } catch (IllegalArgumentException ex) {
          errors.add(ex.getMessage());
        }
      }

      intermediate.add(
          new IntermediateRow(
              pr.rowNumber(),
              rawPart,
              normalizedPart,
              suggestedPart,
              manufacturer,
              description,
              category,
              quantity,
              price,
              Map.copyOf(specs),
              cells,
              needsReview,
              errors));
    }

    Map<String, InventoryItem> existingByPart =
        inventoryRepository.findBySellerIdAndNormalizedPartNumbers(sellerId, allNormParts).stream()
            .collect(
                Collectors.toMap(
                    InventoryItem::normalizedPartNumber, Function.identity(), (a, b) -> a));

    Map<String, Integer> firstSeenRow = new HashMap<>();
    List<InventoryImportRow> evaluated = new ArrayList<>(intermediate.size());

    for (IntermediateRow row : intermediate) {
      ImportRowPreviewStatus status;
      String errorMessage = row.errors().isEmpty() ? null : String.join("; ", row.errors());
      Integer targetItemId = null;

      if (row.needsReview() && row.errors().size() == 1) {
        status = ImportRowPreviewStatus.NEEDS_REVIEW;
      } else if (!row.errors().isEmpty()) {
        status = ImportRowPreviewStatus.INVALID;
      } else if (firstSeenRow.containsKey(row.normalizedPartNumber())) {
        status = ImportRowPreviewStatus.DUPLICATE_IN_FILE;
        errorMessage =
            "Duplicate of row #" + firstSeenRow.get(row.normalizedPartNumber()) + " in file";
      } else {
        firstSeenRow.put(row.normalizedPartNumber(), row.rowNumber());
        InventoryItem existing = existingByPart.get(row.normalizedPartNumber());
        if (existing == null) {
          status = ImportRowPreviewStatus.VALID_NEW;
        } else if (existing.active()) {
          status = ImportRowPreviewStatus.CONFLICT_EXISTING_ACTIVE;
          targetItemId = existing.id();
        } else {
          status = ImportRowPreviewStatus.CONFLICT_EXISTING_INACTIVE;
          targetItemId = existing.id();
        }
      }

      evaluated.add(
          new InventoryImportRow(
              null,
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
              status,
              ImportRowResolutionStatus.PENDING,
              errorMessage,
              targetItemId));
    }

    return List.copyOf(evaluated);
  }

  private InventoryItem buildConflictUpdateItem(
      InventoryItem existing,
      InventoryImportRow row,
      int newQuantity,
      boolean active,
      boolean updateMetadata,
      Instant now) {
    if (!updateMetadata) {
      return new InventoryItem(
          existing.id(),
          existing.sellerId(),
          existing.sellerName(),
          existing.partNumber(),
          existing.normalizedPartNumber(),
          existing.manufacturer(),
          existing.description(),
          existing.category(),
          newQuantity,
          existing.price(),
          existing.specifications(),
          active,
          now);
    }

    String manufacturer =
        row.manufacturer() != null ? row.manufacturer() : existing.manufacturer();
    String description =
        row.description() != null ? row.description() : existing.description();
    PartCategory category =
        row.category() != null && !"OTHER".equals(row.category())
            ? PartCategory.fromStringOrDefault(row.category())
            : existing.category();
    Double price = row.price() != null ? row.price() : existing.price();
    Map<String, String> mergedSpecs = new LinkedHashMap<>(existing.specifications());
    mergedSpecs.putAll(row.specifications());

    return new InventoryItem(
        existing.id(),
        existing.sellerId(),
        existing.sellerName(),
        existing.partNumber(),
        existing.normalizedPartNumber(),
        manufacturer,
        description,
        category,
        newQuantity,
        price,
        Map.copyOf(mergedSpecs),
        active,
        now);
  }

  private Integer parseNonNegativeInteger(String raw) {
    String cleaned = raw.replace(",", "").trim();
    try {
      if (cleaned.contains(".")) {
        double d = Double.parseDouble(cleaned);
        if (d != Math.floor(d) || Double.isInfinite(d) || Double.isNaN(d)) {
          throw new IllegalArgumentException("Quantity must be a whole number (got '" + raw + "')");
        }
        int val = (int) d;
        if (val < 0) {
          throw new IllegalArgumentException("Quantity cannot be negative");
        }
        return val;
      }
      int val = Integer.parseInt(cleaned);
      if (val < 0) {
        throw new IllegalArgumentException("Quantity cannot be negative");
      }
      return val;
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Invalid integer quantity: '" + raw + "'");
    }
  }

  private Double parseNonNegativePrice(String raw) {
    String cleaned = raw.replace("₹", "").replace("INR", "").replace(",", "").trim();
    try {
      double val = Double.parseDouble(cleaned);
      if (!Double.isFinite(val) || val < 0) {
        throw new IllegalArgumentException("Price cannot be negative");
      }
      return val;
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Invalid numeric price: '" + raw + "'");
    }
  }

  private Map<String, String> parseSpecifications(String rawSpecs) {
    Map<String, String> specs = new LinkedHashMap<>();
    if (rawSpecs == null || rawSpecs.isBlank()) {
      return specs;
    }
    String trimmed = rawSpecs.trim();
    if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
      try {
        Map<String, Object> parsed =
            objectMapper.readValue(trimmed, new TypeReference<Map<String, Object>>() {});
        parsed.forEach(
            (k, v) -> {
              if (k != null && !k.isBlank() && v != null && !String.valueOf(v).isBlank()) {
                specs.put(k.trim(), String.valueOf(v).trim());
              }
            });
        return specs;
      } catch (Exception ignored) {
        // Fall through to key:value delimiter parsing
      }
    }
    for (String entry : trimmed.split("[;|]")) {
      String[] pair = entry.split("[:=]", 2);
      if (pair.length == 2 && !pair[0].isBlank() && !pair[1].isBlank()) {
        specs.put(pair[0].trim(), pair[1].trim());
      }
    }
    return specs;
  }

  private Counts countPreviewRows(List<InventoryImportRow> rows) {
    int validNew = 0;
    int conflict = 0;
    int duplicate = 0;
    int invalid = 0;
    for (InventoryImportRow r : rows) {
      switch (r.previewStatus()) {
        case VALID_NEW -> validNew++;
        case CONFLICT_EXISTING_ACTIVE, CONFLICT_EXISTING_INACTIVE -> conflict++;
        case DUPLICATE_IN_FILE -> duplicate++;
        case INVALID, NEEDS_REVIEW -> invalid++;
      }
    }
    return new Counts(validNew, conflict, duplicate, invalid);
  }

  private InventoryImportPreviewResponse toPreviewResponse(InventoryImportBatch batch) {
    List<Integer> targetIds =
        batch.rows().stream()
            .map(InventoryImportRow::targetInventoryItemId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    Map<Integer, InventoryItem> existingItemsById = new HashMap<>();
    for (Integer id : targetIds) {
      inventoryRepository.findById(id).ifPresent(item -> existingItemsById.put(id, item));
    }

    List<ImportPreviewRowResponse> rowDtos =
        batch.rows().stream()
            .map(
                r -> {
                  ExistingInventorySnapshot snapshot = null;
                  if (r.targetInventoryItemId() != null) {
                    InventoryItem ex = existingItemsById.get(r.targetInventoryItemId());
                    if (ex != null) {
                      snapshot =
                          new ExistingInventorySnapshot(
                              ex.id(),
                              ex.quantity(),
                              ex.price(),
                              ex.manufacturer(),
                              ex.description(),
                              ex.category().name(),
                              ex.active(),
                              ex.stockStatus());
                    }
                  }
                  return new ImportPreviewRowResponse(
                      r.rowNumber(),
                      r.rawPartNumber(),
                      r.normalizedPartNumber(),
                      r.suggestedPartNumber(),
                      r.manufacturer(),
                      r.description(),
                      r.category(),
                      r.quantity(),
                      r.price(),
                      r.specifications(),
                      r.rawRowData(),
                      r.previewStatus().name(),
                      r.resolutionStatus().name(),
                      r.errorMessage(),
                      snapshot);
                })
            .toList();

    InventoryImportBatch priorCommitted =
        importRepository
            .findLatestCommittedBySellerIdAndFileSha256(batch.sellerId(), batch.fileSha256())
            .filter(prev -> !Objects.equals(prev.id(), batch.id()))
            .orElse(null);

    boolean duplicateFileDetected = priorCommitted != null;
    Integer duplicateOfBatchId = priorCommitted != null ? priorCommitted.id() : null;
    String duplicateFileWarning =
        priorCommitted != null
            ? "Duplicate file detected: this exact file ("
                + priorCommitted.fileName()
                + ", SHA-256 "
                + batch.fileSha256().substring(0, 12)
                + "...) was already committed in batch #"
                + priorCommitted.id()
                + " on "
                + priorCommitted.confirmedAt()
                + ". Confirming requires explicit duplicate acknowledgement."
            : null;

    return new InventoryImportPreviewResponse(
        batch.id(),
        batch.sellerId(),
        batch.sellerName(),
        batch.fileName(),
        batch.fileType().name(),
        batch.fileSha256(),
        batch.status().name(),
        duplicateFileDetected,
        duplicateOfBatchId,
        duplicateFileWarning,
        batch.detectedHeaders(),
        batch.columnMapping(),
        new ImportSummaryCounts(
            batch.totalRows(),
            batch.validNewCount(),
            batch.conflictCount(),
            batch.duplicateCount(),
            batch.invalidCount(),
            batch.insertedCount(),
            batch.updatedCount(),
            batch.skippedCount(),
            batch.failedCount()),
        batch.createdAt(),
        batch.confirmedAt(),
        rowDtos);
  }

  private InventoryImportCommitResponse toCommitResponse(InventoryImportBatch batch) {
    List<InventoryImportCommitResponse.ImportCommittedRowResponse> rowDtos =
        batch.rows().stream()
            .map(
                r ->
                    new InventoryImportCommitResponse.ImportCommittedRowResponse(
                        r.rowNumber(),
                        r.rawPartNumber(),
                        r.normalizedPartNumber(),
                        r.previewStatus().name(),
                        r.resolutionStatus().name(),
                        r.errorMessage(),
                        r.targetInventoryItemId()))
            .toList();

    return new InventoryImportCommitResponse(
        batch.id(),
        batch.sellerId(),
        batch.fileName(),
        batch.fileSha256(),
        batch.status().name(),
        batch.insertedCount(),
        batch.updatedCount(),
        batch.skippedCount(),
        batch.failedCount(),
        batch.confirmedAt(),
        rowDtos);
  }

  private InventoryImportBatchSummaryResponse toSummaryResponse(InventoryImportBatch batch) {
    return new InventoryImportBatchSummaryResponse(
        batch.id(),
        batch.sellerId(),
        batch.fileName(),
        batch.fileType().name(),
        batch.fileSha256(),
        batch.status().name(),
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
  }

  private InventoryImportRow withResolution(
      InventoryImportRow row, ImportRowResolutionStatus resolution, Integer targetId) {
    return new InventoryImportRow(
        row.id(),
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
        row.previewStatus(),
        resolution,
        row.errorMessage(),
        targetId);
  }

  private String safeValue(String raw) {
    return raw == null ? "" : raw.trim();
  }

  private String nullableText(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return raw.trim();
  }

  private record IntermediateRow(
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
      boolean needsReview,
      List<String> errors) {}

  private record Counts(int validNew, int conflict, int duplicate, int invalid) {}
}
