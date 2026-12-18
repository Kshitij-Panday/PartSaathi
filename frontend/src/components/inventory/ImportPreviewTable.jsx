import StatusBadge from "../common/StatusBadge.jsx";

function RegisterSource({ value }) {
  if (!value) return null;
  let evidence;
  try { evidence = JSON.parse(value); } catch { return null; }
  if (!Array.isArray(evidence?.cells) || typeof evidence.name !== "string" ||
      typeof evidence.engine !== "string" || !Array.isArray(evidence.columns)) return null;
  return <details className="register-evidence">
    <summary>Register source</summary>
    <p>{evidence.name} · Line {Number(evidence.line)} · {evidence.engine}</p>
    {evidence.cells.map((cell, i) => <p key={i}>
      {String(evidence.columns[i]?.name)} · {String(cell?.original || "blank")}
      {Number.isFinite(cell?.score) && " (" + Math.round(cell.score * 100) + "%)"}
      {cell?.value !== cell?.original && " → " + String(cell?.value || "blank")}
    </p>)}
    <small>SHA-256 {String(evidence.sha256)}</small>
  </details>;
}

const STATUS_BADGE_MAP = {
  VALID_NEW: { variant: "yes", label: "VALID_NEW" },
  CONFLICT_EXISTING_ACTIVE: { variant: "demo", label: "CONFLICT_EXISTING_ACTIVE" },
  CONFLICT_EXISTING_INACTIVE: { variant: "active", label: "CONFLICT_EXISTING_INACTIVE" },
  DUPLICATE_IN_FILE: { variant: "no", label: "DUPLICATE_IN_FILE" },
  INVALID: { variant: "error", label: "INVALID" },
  NEEDS_REVIEW: { variant: "demo", label: "NEEDS_REVIEW" },
};

const RESOLUTION_BADGE_MAP = {
  PENDING: "neutral",
  INSERTED: "yes",
  UPDATED_ADD: "info",
  UPDATED_REPLACE: "active",
  REACTIVATED: "active",
  SKIPPED: "neutral",
  NOT_IMPORTED: "no",
};

const SELECTABLE_STATUSES = new Set([
  "VALID_NEW",
  "CONFLICT_EXISTING_ACTIVE",
  "CONFLICT_EXISTING_INACTIVE",
]);

export function isRowSelectable(row) {
  return SELECTABLE_STATUSES.has(row?.previewStatus);
}

export default function ImportPreviewTable({
  rows = [],
  isPending = true,
  selectedRows = new Set(),
  rowOverrides = {},
  conflictPolicy = "SKIP",
  inactivePolicy = "SKIP",
  disabled = false,
  onToggleRow,
  onToggleAllSelectable,
  onRowOverrideChange,
}) {
  if (!rows.length) {
    return (
      <div className="field-hint">No rows found in this import batch.</div>
    );
  }

  const selectableRows = rows.filter(isRowSelectable);
  const allSelected =
    selectableRows.length > 0 && selectableRows.every((r) => selectedRows.has(r.rowNumber));

  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr>
            {isPending && (
              <th style={{ width: "38px" }}>
                <input
                  type="checkbox"
                  aria-label="Select all valid importable rows"
                  checked={allSelected}
                  disabled={disabled || selectableRows.length === 0}
                  onChange={(e) => onToggleAllSelectable(e.target.checked)}
                />
              </th>
            )}
            <th>#</th>
            <th>Part Number</th>
            <th>Details &amp; Specs</th>
            <th>Incoming Qty / Price</th>
            <th>Current Inventory (If Existing)</th>
            <th>Preview Status</th>
            {isPending ? <th>Row Action Override</th> : <th>Outcome</th>}
            <th>Validation / Notes</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => {
            const selectable = isRowSelectable(row);
            const checked = selectable && selectedRows.has(row.rowNumber);
            const statusCfg = STATUS_BADGE_MAP[row.previewStatus] || {
              variant: "neutral",
              label: row.previewStatus,
            };
            const resVariant = RESOLUTION_BADGE_MAP[row.resolutionStatus] || "neutral";
            const override = rowOverrides[row.rowNumber] || {};
            const specEntries = Object.entries(row.specifications || {});
            const isActiveConflict = row.previewStatus === "CONFLICT_EXISTING_ACTIVE";
            const isInactiveConflict = row.previewStatus === "CONFLICT_EXISTING_INACTIVE";

            const effectiveAction =
              override.action ||
              (isActiveConflict ? conflictPolicy : isInactiveConflict ? inactivePolicy : "");

            return (
              <tr
                key={row.rowNumber}
                className={!selectable ? "import-row-excluded" : undefined}
              >
                {isPending && (
                  <td>
                    <input
                      type="checkbox"
                      aria-label={`Select row ${row.rowNumber}`}
                      checked={checked}
                      disabled={disabled || !selectable}
                      onChange={(e) => onToggleRow(row.rowNumber, e.target.checked)}
                    />
                  </td>
                )}
                <td className="tabular field-hint">{row.rowNumber}</td>
                <td>
                  <div className="stack" style={{ gap: "2px" }}>
                    <strong className="mono">
                      {row.normalizedPartNumber || row.rawPartNumber || "—"}
                    </strong>
                      <RegisterSource value={row.rawRowData?.["OCR Evidence"]}/>
                    {row.rawPartNumber &&
                      row.normalizedPartNumber &&
                      row.rawPartNumber !== row.normalizedPartNumber && (
                        <span className="field-hint mono">
                          Raw: {row.rawPartNumber}
                        </span>
                      )}
                    {row.suggestedPartNumber && (
                      <span className="field-hint">
                        Detected in text: <code className="mono">{row.suggestedPartNumber}</code>
                      </span>
                    )}
                  </div>
                </td>
                <td>
                  <div className="stack" style={{ gap: "4px" }}>
                    <span>
                      <strong>{row.manufacturer || "—"}</strong>
                      {row.category && (
                        <>
                          {" "}
                          <span className="badge badge-neutral" style={{ fontSize: "11px" }}>
                            {row.category}
                          </span>
                        </>
                      )}
                    </span>
                    {row.description && (
                      <span className="field-hint">{row.description}</span>
                    )}
                    {specEntries.length > 0 && (
                      <div className="chip-row" style={{ gap: "4px" }}>
                        {specEntries.map(([k, v]) => (
                          <span key={k} className="badge badge-neutral mono" style={{ fontSize: "11px" }}>
                            {k}: {v}
                          </span>
                        ))}
                      </div>
                    )}
                  </div>
                </td>
                <td className="tabular">
                  <div className="stack" style={{ gap: "2px" }}>
                    <strong>Qty: {row.quantity ?? "—"}</strong>
                    <span className="field-hint">
                      Price: {row.price != null ? `₹${Number(row.price).toFixed(2)}` : "—"}
                    </span>
                  </div>
                </td>
                <td>
                  {row.existingItem ? (
                    <div className="import-comparison-box">
                      <div className="tabular">
                        Qty: <strong>{row.existingItem.quantity}</strong> →{" "}
                        <strong>
                          {effectiveAction === "ADD_TO_QUANTITY" && row.quantity != null
                            ? row.existingItem.quantity + row.quantity
                            : effectiveAction === "REPLACE_QUANTITY" ||
                                effectiveAction === "REACTIVATE_AND_UPDATE"
                              ? row.quantity ?? row.existingItem.quantity
                              : row.existingItem.quantity}
                        </strong>
                      </div>
                      <div className="field-hint tabular">
                        Price:{" "}
                        {row.existingItem.price != null
                          ? `₹${Number(row.existingItem.price).toFixed(2)}`
                          : "—"}
                      </div>
                      <div className="field-hint">
                        {row.existingItem.manufacturer || "—"} ·{" "}
                        {row.existingItem.active ? "Active" : "Inactive"}
                      </div>
                    </div>
                  ) : (
                    <span className="field-hint">New item</span>
                  )}
                </td>
                <td>
                  <StatusBadge variant={statusCfg.variant}>{statusCfg.label}</StatusBadge>
                </td>
                {isPending ? (
                  <td>
                    {(isActiveConflict || isInactiveConflict) && checked ? (
                      <div className="stack" style={{ gap: "6px", minWidth: "170px" }}>
                        <select
                          className="select"
                          style={{ padding: "5px 8px", fontSize: "12px" }}
                          aria-label={`Resolution action for row ${row.rowNumber}`}
                          disabled={disabled}
                          value={override.action || ""}
                          onChange={(e) =>
                            onRowOverrideChange(row.rowNumber, {
                              action: e.target.value || null,
                              updateMetadata: override.updateMetadata ?? null,
                            })
                          }
                        >
                          <option value="">
                            Use batch default ({isActiveConflict ? conflictPolicy : inactivePolicy})
                          </option>
                          {isActiveConflict ? (
                            <>
                              <option value="SKIP">SKIP</option>
                              <option value="ADD_TO_QUANTITY">ADD_TO_QUANTITY</option>
                              <option value="REPLACE_QUANTITY">REPLACE_QUANTITY</option>
                            </>
                          ) : (
                            <>
                              <option value="SKIP">SKIP</option>
                              <option value="REACTIVATE_AND_UPDATE">REACTIVATE_AND_UPDATE</option>
                            </>
                          )}
                        </select>
                        {(effectiveAction === "ADD_TO_QUANTITY" ||
                          effectiveAction === "REPLACE_QUANTITY" ||
                          effectiveAction === "REACTIVATE_AND_UPDATE") && (
                          <label className="row" style={{ gap: "5px", fontSize: "11px" }}>
                            <input
                              type="checkbox"
                              disabled={disabled}
                              checked={Boolean(override.updateMetadata)}
                              onChange={(e) =>
                                onRowOverrideChange(row.rowNumber, {
                                  action: override.action || effectiveAction,
                                  updateMetadata: e.target.checked,
                                })
                              }
                            />
                            <span>Update metadata</span>
                          </label>
                        )}
                      </div>
                    ) : (
                      <span className="field-hint">
                        {!selectable
                          ? "Excluded (not commitable)"
                          : checked
                            ? "Insert new"
                            : "Unselected (skip)"}
                      </span>
                    )}
                  </td>
                ) : (
                  <td>
                    <StatusBadge variant={resVariant}>{row.resolutionStatus}</StatusBadge>
                  </td>
                )}
                <td style={{ maxWidth: "240px" }}>
                  {row.errorMessage ? (
                    <span className="field-hint" style={{ color: "var(--danger-700)" }}>
                      {row.errorMessage}
                    </span>
                  ) : isActiveConflict ? (
                    <span className="field-hint">Matches existing active supplier stock.</span>
                  ) : isInactiveConflict ? (
                    <span className="field-hint">Matches inactive (soft-deleted) item.</span>
                  ) : (
                    <span className="field-hint">Ready</span>
                  )}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
