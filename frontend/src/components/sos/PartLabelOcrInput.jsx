import { useEffect, useRef, useState } from "react";
import Button from "../common/Button.jsx";
import ErrorMessage from "../common/ErrorMessage.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import {
  disposeOcrEngine,
  initializeOcrEngine,
  runPartLabelOcr,
  validateImageFile,
} from "../../services/ocrService.js";
import {
  buildConfirmedSosText,
  extractPartCandidates,
} from "../../services/partCandidateExtractor.js";

export default function PartLabelOcrInput({ disabled, onApplyConfirmedText, forSearch = false }) {
  const fileInputRef = useRef(null);
  const inFlightRef = useRef(false);

  const [selectedFile, setSelectedFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState("");
  const [status, setStatus] = useState("idle"); // idle | selected | initializing | processing | completed | error | confirmed
  const [error, setError] = useState("");

  const [ocrMeta, setOcrMeta] = useState(null);
  const [editedText, setEditedText] = useState("");
  const [selectedCandidate, setSelectedCandidate] = useState("");

  useEffect(() => {
    return () => {
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
      }
    };
  }, [previewUrl]);

  useEffect(() => {
    return () => {
      disposeOcrEngine();
    };
  }, []);

  const extraction = extractPartCandidates(editedText);
  const isUncertain =
    status === "completed" &&
    (Boolean(ocrMeta?.isUncertain) || extraction.candidates.length === 0);

  function resetSelection({ triggerPicker = false } = {}) {
    setSelectedFile(null);
    setStatus("idle");
    setError("");
    setOcrMeta(null);
    setEditedText("");
    setSelectedCandidate("");
    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
      setPreviewUrl("");
    }
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
      if (triggerPicker) {
        fileInputRef.current.click();
      }
    }
  }

  function handleFileChange(event) {
    const file = event.target.files?.[0];
    if (!file) return;

    const validation = validateImageFile(file);
    if (!validation.valid) {
      setError(validation.error);
      setSelectedFile(null);
      setOcrMeta(null);
      setEditedText("");
      setSelectedCandidate("");
      setStatus("error");
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
        setPreviewUrl("");
      }
      if (fileInputRef.current) {
        fileInputRef.current.value = "";
      }
      return;
    }

    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }

    setError("");
    setOcrMeta(null);
    setEditedText("");
    setSelectedCandidate("");
    setSelectedFile(file);
    setPreviewUrl(URL.createObjectURL(file));
    setStatus("selected");
  }

  async function handleRunOcr() {
    if (!selectedFile || inFlightRef.current || disabled) return;
    inFlightRef.current = true;
    setError("");

    try {
      setStatus("initializing");
      await initializeOcrEngine();

      setStatus("processing");
      const result = await runPartLabelOcr(selectedFile);
      const extracted = extractPartCandidates(result.rawText);

      setOcrMeta(result);
      setEditedText(result.rawText);
      setSelectedCandidate(extracted.primaryPart || "");
      setStatus("completed");
    } catch (err) {
      setStatus("error");
      setError(
        err instanceof Error
          ? `${err.message} You can still enter the part details manually below.`
          : "OCR failed. You can still enter the part details manually below."
      );
    } finally {
      inFlightRef.current = false;
    }
  }

  function handleEditedTextChange(value) {
    setEditedText(value);
    const updated = extractPartCandidates(value);
    if (selectedCandidate && !updated.candidates.includes(selectedCandidate)) {
      setSelectedCandidate(updated.primaryPart || "");
    } else if (!selectedCandidate && updated.primaryPart) {
      setSelectedCandidate(updated.primaryPart);
    }
    if (status === "confirmed") {
      setStatus("completed");
    }
  }

  function handleConfirmDetails() {
    const selectedDetail = extraction.candidateDetails.find(
      (item) => item.value === selectedCandidate
    );
    const confirmedText = forSearch
      ? (selectedCandidate ? [extraction.manufacturer, selectedCandidate].filter(Boolean).join(" ") : editedText.trim())
      : buildConfirmedSosText({
      manufacturer: extraction.manufacturer,
      selectedCandidate,
      candidateKind: selectedDetail?.kind,
      editedText,
    });
    if (!confirmedText) {
      setError("Enter or select part details first.");
      return;
    }
    setError("");
    setStatus("confirmed");
    if (onApplyConfirmedText) {
      onApplyConfirmedText(confirmedText);
    }
  }

  function renderStatusBadge() {
    switch (status) {
      case "selected":
        return <StatusBadge variant="info">Image selected</StatusBadge>;
      case "initializing":
        return <StatusBadge variant="info">Initializing OCR engine...</StatusBadge>;
      case "processing":
        return <StatusBadge variant="info">Scanning label...</StatusBadge>;
      case "completed":
        return isUncertain ? (
          <StatusBadge variant="warning">Low confidence / verify part</StatusBadge>
        ) : (
          <StatusBadge variant="success">Extraction completed</StatusBadge>
        );
      case "confirmed":
        return <StatusBadge variant="success">{forSearch ? "Review your search before submitting" : "Confirmed into SOS description"}</StatusBadge>;
      case "error":
        return <StatusBadge variant="danger">OCR failed · Manual entry available</StatusBadge>;
      default:
        return <StatusBadge variant="neutral">No image selected (Optional)</StatusBadge>;
    }
  }

  const busy = status === "initializing" || status === "processing" || disabled;

  return (
    <section
      className="stack"
      style={{
        border: "1px solid var(--border-subtle)",
        borderRadius: "var(--radius-md)",
        padding: "14px",
        backgroundColor: "var(--bg-subtle)",
      }}
    >
      <div className="row-between">
        <div>
          <strong style={{ fontSize: "13px" }}>Optional: Scan Part Label or Nameplate (OCR)</strong>
          <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "2px" }}>
            Upload JPG, PNG, or WebP (max 10 MB). Runs in your browser—review and confirm before submitting.
          </p>
        </div>
        {renderStatusBadge()}
      </div>

      <ErrorMessage message={error} onDismiss={() => setError("")} />

      <div className="row" style={{ gap: "10px", flexWrap: "wrap" }}>
        <input
          ref={fileInputRef}
          id="sos-label-image-input"
          type="file"
          accept="image/jpeg,image/jpg,image/png,image/webp"
          onChange={handleFileChange}
          disabled={busy}
        />
        {selectedFile && (
          <>
            <Button type="button" variant="secondary" size="sm" disabled={busy} onClick={() => resetSelection({ triggerPicker: true })}>
              Replace Image
            </Button>
            <Button type="button" variant="ghost" size="sm" disabled={busy} onClick={() => resetSelection()}>
              Remove Image
            </Button>
          </>
        )}
      </div>

      {previewUrl && (
        <div className="stack" style={{ gap: "10px" }}>
          <img
            src={previewUrl}
            alt="Spare-part label preview"
            style={{
              maxWidth: "100%",
              maxHeight: "220px",
              objectFit: "contain",
              borderRadius: "6px",
              border: "1px solid var(--border-subtle)",
              backgroundColor: "var(--bg-surface)",
              padding: "6px",
            }}
          />
          <div className="row" style={{ gap: "10px" }}>
            <Button type="button" variant="primary" size="sm" loading={busy} onClick={handleRunOcr}>
              {status === "initializing"
                ? "Initializing PaddleOCR..."
                : status === "processing"
                  ? "Extracting Text..."
                  : "Scan Label with PaddleOCR"}
            </Button>
            <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              {selectedFile.name} ({(selectedFile.size / 1024).toFixed(0)} KB)
            </span>
          </div>
        </div>
      )}

      {(status === "completed" || status === "confirmed") && (
        <div
          className="stack"
          style={{
            gap: "10px",
            borderTop: "1px solid var(--border-subtle)",
            paddingTop: "12px",
          }}
        >
          <div className="row-between" style={{ fontSize: "12px", color: "var(--text-muted)" }}>
            <span>
              OCR time: {ocrMeta?.ocrMs ?? 0} ms
              {ocrMeta?.averageConfidence != null
                ? ` · Avg confidence: ${(ocrMeta.averageConfidence * 100).toFixed(0)}%`
                : ""}
            </span>
            {extraction.manufacturer && (
              <span>
                Manufacturer: <strong>{extraction.manufacturer}</strong>
              </span>
            )}
          </div>

          {isUncertain && (
            <div className="alert alert-warning" role="status" style={{ fontSize: "12px" }}>
              OCR output may be incomplete or uncertain. Verify and edit the part identifier below—never rely on unverified compatibility.
            </div>
          )}

          <div className="field">
            <label className="field-label" htmlFor="ocr-extracted-text">
              Extracted OCR text (editable)
            </label>
            <textarea
              id="ocr-extracted-text"
              className="textarea"
              rows={3}
              value={editedText}
              onChange={(e) => handleEditedTextChange(e.target.value)}
              disabled={disabled}
              placeholder="No readable text detected. Enter the part details manually."
            />
          </div>

          <div className="field">
            <span className="field-label">
              {extraction.candidateDetails.length > 0
                ? "Detected identifiers (verify before confirming)"
                : "No clear part-number candidate detected"}
            </span>
            {extraction.candidateDetails.length > 0 ? (
              <div className="chip-row">
                {extraction.candidateDetails.map((detail) => {
                  const active = selectedCandidate === detail.value;
                  return (
                    <button
                      key={detail.value}
                      type="button"
                      className="chip"
                      disabled={disabled}
                      style={
                        active
                          ? {
                              borderColor: "var(--primary-600)",
                              backgroundColor: "var(--primary-50, #eff6ff)",
                              fontWeight: 700,
                            }
                          : undefined
                      }
                      onClick={() => {
                        setSelectedCandidate(detail.value);
                        if (status === "confirmed") setStatus("completed");
                      }}
                    >
                      <span className="mono">{detail.value}</span>
                      <span style={{ fontSize: "11px", color: "var(--text-muted)", marginLeft: "6px" }}>
                        · {detail.label}
                      </span>
                    </button>
                  );
                })}
              </div>
            ) : (
              <span className="field-hint">
                Edit the extracted text above or type the part number directly in the {forSearch ? "search field" : "SOS description"}.
              </span>
            )}
          </div>

          <div className="row-between">
            <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              Review the text before using it. You control submission.
            </span>
            <Button
              type="button"
              variant="success"
              size="sm"
              disabled={disabled || (!selectedCandidate && !editedText.trim())}
              onClick={handleConfirmDetails}
            >
              {forSearch ? "Use in search" : "Confirm & Use in SOS"}
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
