import { useEffect, useState } from "react";
import Button from "../common/Button.jsx";

const TARGET_FIELDS = [
  { key: "partNumber", label: "Part Number *", required: true },
  { key: "quantity", label: "Quantity *", required: true },
  { key: "description", label: "Description", required: false },
  { key: "manufacturer", label: "Manufacturer / Brand", required: false },
  { key: "price", label: "Unit Price", required: false },
  { key: "category", label: "Category", required: false },
  { key: "specifications", label: "Specifications (JSON / key:value)", required: false },
];

export default function ImportColumnMapper({
  detectedHeaders = [],
  columnMapping = {},
  disabled = false,
  remapping = false,
  onApplyMapping,
}) {
  const [draft, setDraft] = useState({});
  const [newSpecHeader, setNewSpecHeader] = useState("");
  const [newSpecKey, setNewSpecKey] = useState("");

  useEffect(() => {
    setDraft(columnMapping || {});
  }, [columnMapping]);

  const mappedHeaders = new Set(Object.values(draft).filter(Boolean));
  const unmappedHeaders = detectedHeaders.filter((h) => !mappedHeaders.has(h));
  const specEntries = Object.entries(draft).filter(([key, val]) => key.startsWith("spec.") && val);

  const hasChanges = JSON.stringify(draft) !== JSON.stringify(columnMapping || {});

  function handleFieldChange(fieldKey, headerValue) {
    setDraft((prev) => ({
      ...prev,
      [fieldKey]: headerValue,
    }));
  }

  function handleAddSpecMapping(sourceHeader, customKey) {
    const cleanKey = (customKey || sourceHeader || "")
      .trim()
      .replace(/\s+/g, "_")
      .replace(/[^a-zA-Z0-9_.-]/g, "");
    if (!sourceHeader || !cleanKey) return;
    setDraft((prev) => ({
      ...prev,
      [`spec.${cleanKey}`]: sourceHeader,
    }));
    setNewSpecHeader("");
    setNewSpecKey("");
  }

  function handleRemoveSpecMapping(specTarget) {
    setDraft((prev) => ({
      ...prev,
      [specTarget]: "",
    }));
  }

  function handleSubmit() {
    onApplyMapping(draft);
  }

  return (
    <div className="import-subpanel stack">
      <div className="row-between">
        <div>
          <h3 className="import-subpanel-title">Column Mapping</h3>
          <p className="field-hint">
            Automatically matched from spreadsheet headers. Adjust any field or map additional columns as specifications without re-uploading.
          </p>
        </div>
        <Button
          size="sm"
          variant="secondary"
          disabled={disabled || !hasChanges}
          loading={remapping}
          onClick={handleSubmit}
        >
          Apply Mapping &amp; Re-validate
        </Button>
      </div>

      <div className="grid-3">
        {TARGET_FIELDS.map((field) => (
          <div className="field" key={field.key}>
            <label className="field-label" htmlFor={`map-${field.key}`}>
              {field.label}
            </label>
            <select
              id={`map-${field.key}`}
              className="select"
              value={draft[field.key] || ""}
              disabled={disabled || remapping}
              onChange={(e) => handleFieldChange(field.key, e.target.value)}
            >
              <option value="">— Not mapped —</option>
              {detectedHeaders.map((header) => (
                <option key={header} value={header}>
                  {header}
                </option>
              ))}
            </select>
          </div>
        ))}
      </div>

      {specEntries.length > 0 && (
        <div className="stack" style={{ gap: "6px" }}>
          <span className="field-label">Mapped Specification Columns</span>
          <div className="chip-row">
            {specEntries.map(([target, header]) => (
              <span key={target} className="badge badge-info mono">
                {header} → {target.replace(/^spec\./, "")}
                {!disabled && (
                  <button
                    type="button"
                    className="import-chip-remove"
                    aria-label={`Unmap specification ${header}`}
                    onClick={() => handleRemoveSpecMapping(target)}
                  >
                    ×
                  </button>
                )}
              </span>
            ))}
          </div>
        </div>
      )}

      <div className="stack" style={{ gap: "8px" }}>
        <div className="row-between">
          <span className="field-label">
            Unmapped File Columns ({unmappedHeaders.length})
          </span>
        </div>

        {unmappedHeaders.length === 0 ? (
          <span className="field-hint">All uploaded columns are currently mapped.</span>
        ) : (
          <div className="row" style={{ gap: "8px", flexWrap: "wrap", alignItems: "center" }}>
            {unmappedHeaders.map((header) => (
              <span key={header} className="badge badge-neutral">
                <span className="mono">{header}</span>
                {!disabled && (
                  <button
                    type="button"
                    className="import-chip-action"
                    onClick={() => handleAddSpecMapping(header, header)}
                  >
                    + Map as Spec
                  </button>
                )}
              </span>
            ))}
          </div>
        )}

        {!disabled && unmappedHeaders.length > 0 && (
          <div className="row" style={{ gap: "8px", flexWrap: "wrap", alignItems: "flex-end" }}>
            <div className="field" style={{ minWidth: "180px" }}>
              <label className="field-label" htmlFor="custom-spec-header">
                Source Column
              </label>
              <select
                id="custom-spec-header"
                className="select"
                value={newSpecHeader}
                onChange={(e) => setNewSpecHeader(e.target.value)}
              >
                <option value="">Select column...</option>
                {unmappedHeaders.map((h) => (
                  <option key={h} value={h}>
                    {h}
                  </option>
                ))}
              </select>
            </div>
            <div className="field" style={{ minWidth: "180px" }}>
              <label className="field-label" htmlFor="custom-spec-key">
                Specification Attribute Key
              </label>
              <input
                id="custom-spec-key"
                type="text"
                className="input"
                placeholder="e.g. bore or voltage"
                value={newSpecKey}
                onChange={(e) => setNewSpecKey(e.target.value)}
              />
            </div>
            <Button
              size="sm"
              variant="secondary"
              disabled={!newSpecHeader || remapping}
              onClick={() => handleAddSpecMapping(newSpecHeader, newSpecKey || newSpecHeader)}
            >
              Add Spec Mapping
            </Button>
          </div>
        )}
      </div>
    </div>
  );
}
