import { useEffect, useMemo, useRef, useState } from "react";
import Button from "../common/Button.jsx";
import ConfirmDialog from "../common/ConfirmDialog.jsx";
import ErrorMessage from "../common/ErrorMessage.jsx";
import { AlertIcon, CheckCircleIcon, UploadIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import {
  cancelInventoryImport,
  confirmInventoryImport,
  getInventoryImportBatch,
  previewInventoryImport,
  remapInventoryImportColumns,
} from "../../services/inventoryApi.js";
import {
  downloadImportRowReport,
  downloadSampleInventoryTemplate,
} from "../../utils/csvExport.js";
import ImportColumnMapper from "./ImportColumnMapper.jsx";
import PaperRegisterOcrSection from "./PaperRegisterOcrSection.jsx";
import ImportPreviewTable, { isRowSelectable } from "./ImportPreviewTable.jsx";

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes < 0) return "0 B";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function getDefaultSelectedRowSet(batch) {
  const next = new Set();
  for (const row of batch?.rows || []) {
    if (isRowSelectable(row)) {
      next.add(row.rowNumber);
    }
  }
  return next;
}

export default function BulkImportSection({
  sellerId,
  sellerLabel,
  resumeBatchId = null,
  onClearResumeBatch,
  onImportCompleted,
  onHistoryChanged,
}) {
  const fileInputRef = useRef(null);
  const [paper, setPaper] = useState(false);

  const [selectedFile, setSelectedFile] = useState(null);
  const [dragOver, setDragOver] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [remapping, setRemapping] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [retryAvailable, setRetryAvailable] = useState(false);

  const [error, setError] = useState("");
  const [feedback, setFeedback] = useState("");
  const [batch, setBatch] = useState(null);
  const [commitResult, setCommitResult] = useState(null);

  const [selectedRows, setSelectedRows] = useState(new Set());
  const [conflictPolicy, setConflictPolicy] = useState("SKIP");
  const [inactivePolicy, setInactivePolicy] = useState("SKIP");
  const [updateMetadataOnConflict, setUpdateMetadataOnConflict] = useState(false);
  const [acknowledgeDuplicateFile, setAcknowledgeDuplicateFile] = useState(false);
  const [rowOverrides, setRowOverrides] = useState({});
  const [confirmDialogOpen, setConfirmDialogOpen] = useState(false);

  // Reset staged state cleanly when supplier changes.
  useEffect(() => {
    setSelectedFile(null);
    setBatch(null);
    setCommitResult(null);
    setSelectedRows(new Set());
    setRowOverrides({});
    setConflictPolicy("SKIP");
    setInactivePolicy("SKIP");
    setUpdateMetadataOnConflict(false);
    setAcknowledgeDuplicateFile(false);
    setRetryAvailable(false);
    setError("");
    setFeedback("");
  }, [sellerId]);

  // Allow resuming a pending batch from the history panel.
  useEffect(() => {
    if (!resumeBatchId) return;
    let active = true;
    (async () => {
      setUploading(true);
      setError("");
      setFeedback("");
      try {
        const res = await getInventoryImportBatch(resumeBatchId, sellerId);
        if (!active) return;
        const loaded = res.data;
        setBatch(loaded);
        setCommitResult(null);
        setSelectedRows(getDefaultSelectedRowSet(loaded));
        setRowOverrides({});
        setAcknowledgeDuplicateFile(false);
        setRetryAvailable(false);
      } catch (err) {
        if (active) {
          setError(err?.message || "Failed to load staged import batch.");
        }
      } finally {
        if (active) {
          setUploading(false);
          onClearResumeBatch?.();
        }
      }
    })();
    return () => {
      active = false;
    };
  }, [resumeBatchId, sellerId, onClearResumeBatch]);

  function applyPreviewResponse(previewData) {
    setBatch(previewData);
    setCommitResult(null);
    setSelectedRows(getDefaultSelectedRowSet(previewData));
    setRowOverrides({});
    setAcknowledgeDuplicateFile(false);
    setRetryAvailable(false);
  }

  async function handleFilePicked(file) {
    if (!file) return;
    setSelectedFile(file);
    setError("");
    setFeedback("");
    setUploading(true);
    try {
      const res = await previewInventoryImport({ sellerId, file });
      applyPreviewResponse(res.data);
      setFeedback(
        `Staged batch #${res.data.batchId} (${res.data.fileName}). Review detected columns and rows before confirming.`
      );
      await onHistoryChanged?.();
    } catch (err) {
      setBatch(null);
      setCommitResult(null);
      setError(err?.message || "Failed to upload and preview inventory file.");
    } finally {
      setUploading(false);
    }
  }

  function handleDrop(event) {
    event.preventDefault();
    setDragOver(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      handleFilePicked(file);
    }
  }

  async function handleRemap(nextMapping) {
    if (!batch) return;
    setRemapping(true);
    setError("");
    setFeedback("");
    try {
      const res = await remapInventoryImportColumns(batch.batchId, {
        sellerId,
        columnMapping: nextMapping,
      });
      applyPreviewResponse(res.data);
      setFeedback(`Updated column mapping and re-validated batch #${res.data.batchId}.`);
    } catch (err) {
      setError(err?.message || "Failed to apply column mapping.");
    } finally {
      setRemapping(false);
    }
  }

  function handleToggleRow(rowNumber, checked) {
    setSelectedRows((prev) => {
      const next = new Set(prev);
      if (checked) next.add(rowNumber);
      else next.delete(rowNumber);
      return next;
    });
  }

  function handleToggleAllSelectable(checked) {
    if (!batch) return;
    if (checked) {
      setSelectedRows(getDefaultSelectedRowSet(batch));
    } else {
      setSelectedRows(new Set());
    }
  }

  function handleRowOverrideChange(rowNumber, overrideValue) {
    setRowOverrides((prev) => {
      const next = { ...prev };
      if (!overrideValue?.action && overrideValue?.updateMetadata == null) {
        delete next[rowNumber];
      } else {
        next[rowNumber] = overrideValue;
      }
      return next;
    });
  }

  // Compute live confirmation projection strictly matching backend selection/policy rules.
  const projection = useMemo(() => {
    const rows = batch?.rows || [];
    let selectedValid = 0;
    let invalidOrReview = 0;
    let duplicate = 0;
    let conflicts = 0;
    let estimatedInsert = 0;
    let estimatedUpdate = 0;
    let estimatedSkip = 0;
    let destructiveActionSelected = false;

    for (const row of rows) {
      if (row.previewStatus === "DUPLICATE_IN_FILE") {
        duplicate++;
        continue;
      }
      if (row.previewStatus === "INVALID" || row.previewStatus === "NEEDS_REVIEW") {
        invalidOrReview++;
        continue;
      }

      const isConflict =
        row.previewStatus === "CONFLICT_EXISTING_ACTIVE" ||
        row.previewStatus === "CONFLICT_EXISTING_INACTIVE";
      if (isConflict) {
        conflicts++;
      }

      if (!selectedRows.has(row.rowNumber)) {
        estimatedSkip++;
        continue;
      }

      selectedValid++;
      if (row.previewStatus === "VALID_NEW") {
        estimatedInsert++;
        continue;
      }

      const ov = rowOverrides[row.rowNumber];
      const action =
        ov?.action ||
        (row.previewStatus === "CONFLICT_EXISTING_ACTIVE" ? conflictPolicy : inactivePolicy);

      if (action === "SKIP") {
        estimatedSkip++;
      } else {
        estimatedUpdate++;
        if (action === "REPLACE_QUANTITY" || action === "REACTIVATE_AND_UPDATE") {
          destructiveActionSelected = true;
        }
      }
    }

    return {
      totalRows: rows.length,
      selectedValid,
      invalidOrReview,
      duplicate,
      conflicts,
      estimatedInsert,
      estimatedUpdate,
      estimatedSkip,
      destructiveActionSelected,
    };
  }, [batch, selectedRows, conflictPolicy, inactivePolicy, rowOverrides]);

  function buildConfirmPayload() {
    const overridesList = Object.entries(rowOverrides)
      .filter(([, v]) => v && (v.action || v.updateMetadata != null))
      .map(([rowNumber, v]) => ({
        rowNumber: Number(rowNumber),
        action: v.action || null,
        updateMetadata: v.updateMetadata ?? null,
      }));

    return {
      sellerId,
      conflictPolicy,
      inactivePolicy,
      updateMetadataOnConflict,
      acknowledgeDuplicateFile,
      selectedRowNumbers: Array.from(selectedRows).sort((a, b) => a - b),
      rowOverrides: overridesList,
    };
  }

  function handleConfirmClick() {
    if (!batch || confirming) return;
    setError("");
    if (batch.duplicateFileDetected && !acknowledgeDuplicateFile) {
      setError(
        `This file matches previously committed batch #${batch.duplicateOfBatchId}. Acknowledge the duplicate-file warning before confirming.`
      );
      return;
    }
    if (projection.selectedValid === 0) {
      setError("Select at least one valid or resolvable row before confirming.");
      return;
    }
    if (projection.destructiveActionSelected) {
      setConfirmDialogOpen(true);
      return;
    }
    executeConfirm();
  }

  async function executeConfirm() {
    if (!batch || confirming) return;
    setConfirmDialogOpen(false);
    setConfirming(true);
    setRetryAvailable(false);
    setError("");
    setFeedback("");

    try {
      const res = await confirmInventoryImport(batch.batchId, buildConfirmPayload());
      setCommitResult(res.data);

      // Refresh full batch snapshot so row outcomes and specs remain visible.
      const detailRes = await getInventoryImportBatch(batch.batchId, sellerId);
      setBatch(detailRes.data);

      setFeedback(
        `Import batch #${res.data.batchId} committed: ${res.data.insertedCount} inserted, ${res.data.updatedCount} updated, ${res.data.skippedCount} skipped, ${res.data.failedCount} excluded/failed.`
      );
      await onImportCompleted?.();
    } catch (err) {
      if (err?.isNetworkError) {
        setRetryAvailable(true);
      }
      setError(err?.message || "Failed to confirm inventory import.");
    } finally {
      setConfirming(false);
    }
  }

  async function handleCancelBatch() {
    if (!batch || cancelling) return;
    setCancelling(true);
    setError("");
    setFeedback("");
    try {
      await cancelInventoryImport(batch.batchId, sellerId);
      const refreshed = await getInventoryImportBatch(batch.batchId, sellerId);
      setBatch(refreshed.data);
      setFeedback(`Import batch #${batch.batchId} cancelled. Inventory records were not modified.`);
      await onHistoryChanged?.();
    } catch (err) {
      setError(err?.message || "Failed to cancel import batch.");
    } finally {
      setCancelling(false);
    }
  }

  function handleResetStage() {
    setPaper(false);
    setBatch(null);
    setCommitResult(null);
    setSelectedFile(null);
    setSelectedRows(new Set());
    setRowOverrides({});
    setAcknowledgeDuplicateFile(false);
    setRetryAvailable(false);
    setError("");
    setFeedback("");
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
  }

  const isPending = batch?.status === "PENDING_CONFIRMATION";
  const confirmBlockedByDuplicate =
    Boolean(batch?.duplicateFileDetected) && !acknowledgeDuplicateFile;

  return (
    <section className="card stack">
      <div className="row-between">
        <div>
          <h2 className="card-title">Bulk Inventory Import</h2>
          <p className="card-subtitle">
            {IS_JUDGE_MODE
              ? `Upload factory stock sheets for ${sellerLabel}. All rows are validated and previewed before stock updates.`
              : `Staged upload, header mapping, duplicate SHA-256 checks, and transactional PostgreSQL commit for ${sellerLabel}.`}
          </p>
        </div>
        <div className="row" style={{ gap: "8px" }}>
          <Button size="sm" variant="secondary" onClick={downloadSampleInventoryTemplate}>
            Download Sample CSV Template
          </Button>
          {batch && (
            <Button size="sm" variant="ghost" onClick={handleResetStage}>
              Upload Another File
            </Button>
          )}
        </div>
      </div>

      {!batch && <div className="row" style={{ gap: 8, flexWrap: "wrap" }}>
        {["CSV / Excel", "Paper Register OCR"].map((label, index) =>
          <Button key={label} aria-pressed={paper === Boolean(index)} disabled={uploading}
            variant={paper === Boolean(index) ? "primary" : "secondary"}
            onClick={() => { setPaper(Boolean(index)); setError(""); setSelectedFile(null); }}>
            {label}
          </Button>)}
      </div>}
      {!batch && paper && <PaperRegisterOcrSection key={sellerId}
        uploading={uploading} onPreview={handleFilePicked}/>}
      {!batch && !paper && (
        <div className="stack">
          <div
            className={`import-dropzone ${dragOver ? "drag-over" : ""}`}
            onDragOver={(e) => {
              e.preventDefault();
              setDragOver(true);
            }}
            onDragLeave={() => setDragOver(false)}
            onDrop={handleDrop}
          >
            <input
              ref={fileInputRef}
              id="bulk-import-file-input"
              type="file"
              accept=".csv,.xlsx"
              style={{ display: "none" }}
              disabled={uploading}
              onChange={(e) => {
                const file = e.target.files?.[0];
                e.target.value = "";
                if (file) handleFilePicked(file);
              }}
            />
            <div className="import-dropzone-icon">
              <UploadIcon size={24} />
            </div>
            <div className="stack" style={{ gap: "4px", alignItems: "center" }}>
              <strong>Drag &amp; drop a CSV or Excel (.xlsx) stock file here</strong>
              <span className="field-hint">
                Maximum 5 MB · Parsed and validated server-side before modifying inventory
              </span>
              {selectedFile && (
                <span className="badge badge-info">
                  {selectedFile.name} ({formatBytes(selectedFile.size)})
                </span>
              )}
            </div>
            <Button
              type="button"
              variant="primary"
              size="sm"
              loading={uploading}
              onClick={() => fileInputRef.current?.click()}
            >
              Browse CSV / XLSX File
            </Button>
          </div>

          <div className="import-subpanel">
            <div className="import-subpanel-title" style={{ marginBottom: "4px" }}>
              Supported Spreadsheet Columns
            </div>
            <p className="field-hint">
              Common header names are recognized automatically:{" "}
              <strong>Part Number</strong> (Part No / Item Code / SKU),{" "}
              <strong>Quantity</strong> (Stock / On Hand / Units),{" "}
              <strong>Description</strong> (Item Name / Particulars),{" "}
              <strong>Manufacturer</strong> (Brand / OEM / Make),{" "}
              <strong>Price</strong> (Unit Price / Rate / MRP),{" "}
              <strong>Category</strong> (BEARING, BELT, MOTOR, SENSOR, VALVE, OTHER), and{" "}
              <strong>Specifications</strong> (or extra columns such as <code className="mono">bore</code>,{" "}
              <code className="mono">closure</code>, <code className="mono">voltage</code>).
            </p>
          </div>
        </div>
      )}

      <ErrorMessage message={error} onDismiss={() => setError("")} />

      {retryAvailable && batch?.status === "PENDING_CONFIRMATION" && (
        <div className="alert alert-warning">
          <span>
            Connection interrupted while confirming batch #{batch.batchId}. Safe to retry — backend confirmation is idempotent and prevents double increments.
          </span>
          <Button size="sm" variant="primary" loading={confirming} onClick={executeConfirm}>
            Retry Confirmation
          </Button>
        </div>
      )}

      {feedback && (
        <div className="alert alert-success" role="status">
          <div className="row" style={{ gap: "8px" }}>
            <CheckCircleIcon size={16} />
            <span>{feedback}</span>
          </div>
        </div>
      )}

      {/* Active Batch Review & Confirmation Workspace */}
      {batch && (
        <div className="stack">
          <div className="import-subpanel row-between">
            <div className="stack" style={{ gap: "2px" }}>
              <div className="row" style={{ gap: "8px" }}>
                <strong>
                  Batch #{batch.batchId}: {batch.fileName}
                </strong>
                <StatusBadge variant="neutral">{batch.fileType}</StatusBadge>
                <StatusBadge
                  variant={
                    batch.status === "COMMITTED"
                      ? "yes"
                      : batch.status === "CANCELLED"
                        ? "no"
                        : "demo"
                  }
                >
                  {batch.status}
                </StatusBadge>
              </div>
              <span className="field-hint">
                {selectedFile ? `File size: ${formatBytes(selectedFile.size)} · ` : ""}
                SHA-256: <code className="mono">{batch.fileSha256?.slice(0, 16)}…</code>
              </span>
            </div>

            <div className="row" style={{ gap: "8px" }}>
              <Button
                size="sm"
                variant="secondary"
                onClick={() => downloadImportRowReport(batch)}
              >
                Download CSV Report
              </Button>
              {isPending && (
                <Button
                  size="sm"
                  variant="danger"
                  loading={cancelling}
                  disabled={confirming || remapping}
                  onClick={handleCancelBatch}
                >
                  Cancel Batch
                </Button>
              )}
            </div>
          </div>

          {/* Duplicate SHA-256 Safeguard */}
          {batch.duplicateFileDetected && (
            <div className="alert alert-warning" role="alert">
              <div className="stack" style={{ gap: "8px", width: "100%" }}>
                <div className="row" style={{ gap: "8px" }}>
                  <AlertIcon size={18} />
                  <strong>Duplicate File Detected (SHA-256 Match)</strong>
                  {batch.duplicateOfBatchId && (
                    <StatusBadge variant="demo">
                      Previous Batch #{batch.duplicateOfBatchId}
                    </StatusBadge>
                  )}
                </div>
                <span>
                  {batch.duplicateFileWarning ||
                    `This file was previously committed in batch #${batch.duplicateOfBatchId}. Confirming again with ADD_TO_QUANTITY will increase supplier stock quantities again.`}
                </span>
                {isPending && (
                  <label className="row" style={{ gap: "8px", cursor: "pointer" }}>
                    <input
                      id="acknowledge-duplicate-file"
                      type="checkbox"
                      checked={acknowledgeDuplicateFile}
                      onChange={(e) => setAcknowledgeDuplicateFile(e.target.checked)}
                    />
                    <strong>
                      I acknowledge this file was previously imported (Batch #
                      {batch.duplicateOfBatchId}) and want to confirm it explicitly.
                    </strong>
                  </label>
                )}
              </div>
            </div>
          )}

          {/* Column Mapper */}
          <ImportColumnMapper
            detectedHeaders={batch.detectedHeaders || []}
            columnMapping={batch.columnMapping || {}}
            disabled={!isPending || confirming}
            remapping={remapping}
            onApplyMapping={handleRemap}
          />

          {/* Conflict Policy Controls (Only when pending) */}
          {isPending && (
            <div className="import-subpanel stack">
              <div className="import-subpanel-title">
                Existing Inventory Conflict Policy
              </div>
              <div className="grid-2">
                <div className="field">
                  <label className="field-label" htmlFor="conflict-policy-select">
                    Active Stock Conflict Policy (Default: SKIP)
                  </label>
                  <select
                    id="conflict-policy-select"
                    className="select"
                    value={conflictPolicy}
                    disabled={confirming || remapping}
                    onChange={(e) => setConflictPolicy(e.target.value)}
                  >
                    <option value="SKIP">SKIP — Keep existing stock unchanged (Safest default)</option>
                    <option value="ADD_TO_QUANTITY">
                      ADD_TO_QUANTITY — Add imported qty to current stock
                    </option>
                    <option value="REPLACE_QUANTITY">
                      REPLACE_QUANTITY — Overwrite current qty with imported qty (Requires confirmation)
                    </option>
                  </select>
                </div>

                <div className="field">
                  <label className="field-label" htmlFor="inactive-policy-select">
                    Inactive (Soft-Deleted) Item Policy
                  </label>
                  <select
                    id="inactive-policy-select"
                    className="select"
                    value={inactivePolicy}
                    disabled={confirming || remapping}
                    onChange={(e) => setInactivePolicy(e.target.value)}
                  >
                    <option value="SKIP">SKIP — Leave inactive records deactivated</option>
                    <option value="REACTIVATE_AND_UPDATE">
                      REACTIVATE_AND_UPDATE — Reactivate and apply imported qty (Requires confirmation)
                    </option>
                  </select>
                </div>
              </div>

              <label className="row" style={{ gap: "8px", fontSize: "13px", cursor: "pointer" }}>
                <input
                  id="update-metadata-checkbox"
                  type="checkbox"
                  checked={updateMetadataOnConflict}
                  disabled={confirming || remapping}
                  onChange={(e) => setUpdateMetadataOnConflict(e.target.checked)}
                />
                <span>
                  Also overwrite existing metadata (manufacturer, description, category, unit price, specifications) on updated conflicts. Leave unchecked so ADD_TO_QUANTITY preserves existing metadata.
                </span>
              </label>

              {conflictPolicy === "ADD_TO_QUANTITY" && !updateMetadataOnConflict && (
                <span className="field-hint">
                  Safeguard active: ADD_TO_QUANTITY will increment quantity only and preserve existing price, manufacturer, description, and specifications.
                </span>
              )}
            </div>
          )}

          {/* Confirmation Summary Strip */}
          <div className="import-summary-grid">
            <div className="import-summary-stat">
              <span className="field-hint">Total Rows</span>
              <strong className="tabular">{projection.totalRows}</strong>
            </div>
            <div className="import-summary-stat">
              <span className="field-hint">Selected Valid</span>
              <strong className="tabular">{projection.selectedValid}</strong>
            </div>
            <div className="import-summary-stat">
              <span className="field-hint">Invalid / Review</span>
              <strong className="tabular">{projection.invalidOrReview}</strong>
            </div>
            <div className="import-summary-stat">
              <span className="field-hint">Duplicate Rows</span>
              <strong className="tabular">{projection.duplicate}</strong>
            </div>
            <div className="import-summary-stat">
              <span className="field-hint">Existing Conflicts</span>
              <strong className="tabular">{projection.conflicts}</strong>
            </div>
            <div className="import-summary-stat">
              <span className="field-hint">
                {isPending ? "Will Insert / Update / Skip" : "Inserted / Updated / Skipped"}
              </span>
              <strong className="tabular">
                {isPending
                  ? `${projection.estimatedInsert} / ${projection.estimatedUpdate} / ${projection.estimatedSkip}`
                  : `${batch.summary?.insertedCount ?? commitResult?.insertedCount ?? 0} / ${batch.summary?.updatedCount ?? commitResult?.updatedCount ?? 0} / ${batch.summary?.skippedCount ?? commitResult?.skippedCount ?? 0}`}
              </strong>
            </div>
          </div>

          {/* Preview & Side-by-Side Conflict Table */}
          <ImportPreviewTable
            rows={batch.rows || []}
            isPending={isPending}
            selectedRows={selectedRows}
            rowOverrides={rowOverrides}
            conflictPolicy={conflictPolicy}
            inactivePolicy={inactivePolicy}
            disabled={confirming || remapping}
            onToggleRow={handleToggleRow}
            onToggleAllSelectable={handleToggleAllSelectable}
            onRowOverrideChange={handleRowOverrideChange}
          />

          {/* Explicit Confirmation Footer */}
          {isPending && (
            <div className="row-between import-subpanel">
              <span className="field-hint">
                {confirmBlockedByDuplicate
                  ? "Explicit duplicate-file acknowledgement above is required before confirming."
                  : projection.selectedValid === 0
                    ? "Select at least one valid row above to enable confirmation."
                    : `Ready to commit ${projection.selectedValid} selected row(s) transactionally. Invalid and duplicate rows remain excluded.`}
              </span>
              <Button
                variant="primary"
                loading={confirming}
                disabled={
                  remapping ||
                  cancelling ||
                  projection.selectedValid === 0 ||
                  confirmBlockedByDuplicate
                }
                onClick={handleConfirmClick}
              >
                Confirm &amp; Commit Selected Rows ({projection.selectedValid})
              </Button>
            </div>
          )}
        </div>
      )}

      <ConfirmDialog
        open={confirmDialogOpen}
        title="Confirm Quantity Replacement or Reactivation"
        description={`You selected REPLACE_QUANTITY or REACTIVATE_AND_UPDATE for this import (${projection.estimatedUpdate} row(s) to update). This will overwrite current stock quantities or reactivate deactivated items. Proceed?`}
        confirmLabel="Yes, Commit Import"
        variant="primary"
        loading={confirming}
        onConfirm={executeConfirm}
        onCancel={() => setConfirmDialogOpen(false)}
      />
    </section>
  );
}
