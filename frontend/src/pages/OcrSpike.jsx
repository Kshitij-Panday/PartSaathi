import { useEffect, useRef, useState } from "react";
import Button from "../components/common/Button.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";

const ALLOWED_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);

export default function OcrSpike() {
  const ocrRef = useRef(null);
  const fileInputRef = useRef(null);

  const [initStatus, setInitStatus] = useState("idle"); // idle | initializing | ready | error
  const [initMs, setInitMs] = useState(null);
  const [initSummary, setInitSummary] = useState(null);
  const [processing, setProcessing] = useState(false);
  const [ocrMs, setOcrMs] = useState(null);
  const [error, setError] = useState("");

  const [selectedFile, setSelectedFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState("");
  const [ocrResult, setOcrResult] = useState(null);

  useEffect(() => {
    return () => {
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
      }
    };
  }, [previewUrl]);

  useEffect(() => {
    return () => {
      if (ocrRef.current) {
        ocrRef.current.dispose().catch(() => {});
        ocrRef.current = null;
      }
    };
  }, []);

  async function ensureOcrReady() {
    if (ocrRef.current) {
      return ocrRef.current;
    }

    setInitStatus("initializing");
    setError("");
    const start = performance.now();

    try {
      const { PaddleOCR } = await import("@paddleocr/paddleocr-js");
      const instance = await PaddleOCR.create({
        lang: "en",
        ocrVersion: "PP-OCRv5",
        worker: true,
        ortOptions: {
          backend: "wasm",
          numThreads: 1,
          simd: true,
        },
      });
      await instance.initialize();
      const elapsed = Math.round(performance.now() - start);
      ocrRef.current = instance;
      setInitMs(elapsed);
      setInitSummary(instance.getInitializationSummary?.() ?? null);
      setInitStatus("ready");
      return instance;
    } catch (err) {
      setInitStatus("error");
      throw err;
    }
  }

  function handleFileChange(event) {
    const file = event.target.files?.[0];
    if (!file) return;

    setError("");
    setOcrResult(null);
    setOcrMs(null);

    if (!ALLOWED_TYPES.has(file.type)) {
      setSelectedFile(null);
      if (previewUrl) URL.revokeObjectURL(previewUrl);
      setPreviewUrl("");
      setError(`Unsupported file type "${file.type || file.name}". Please select JPG, JPEG, PNG, or WebP.`);
      return;
    }

    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }
    setSelectedFile(file);
    setPreviewUrl(URL.createObjectURL(file));
  }

  async function handleRunOcr() {
    if (!selectedFile || processing) return;
    setProcessing(true);
    setError("");
    setOcrResult(null);

    try {
      const ocr = await ensureOcrReady();
      const start = performance.now();
      const [result] = await ocr.predict(selectedFile);
      setOcrMs(Math.round(performance.now() - start));
      setOcrResult(result ?? null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to run PaddleOCR on the selected image.");
    } finally {
      setProcessing(false);
    }
  }

  function handleResetImage() {
    setSelectedFile(null);
    setOcrResult(null);
    setOcrMs(null);
    setError("");
    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
      setPreviewUrl("");
    }
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
      fileInputRef.current.click();
    }
  }

  const rawText = ocrResult?.items?.map((item) => item.text).join("\n") ?? "";

  return (
    <div className="stack" style={{ maxWidth: "820px" }}>
      <section className="card stack">
        <div className="row-between">
          <div>
            <h2 className="card-title">PaddleOCR Isolated Feasibility Prototype</h2>
            <p className="card-subtitle">
              Standalone browser-side test page (not connected to NewSos or the backend).
            </p>
          </div>
          <StatusBadge
            variant={
              initStatus === "ready"
                ? "success"
                : initStatus === "error"
                  ? "danger"
                  : initStatus === "initializing"
                    ? "info"
                    : "neutral"
            }
          >
            Engine: {initStatus}
            {initMs != null ? ` (${initMs} ms)` : ""}
          </StatusBadge>
        </div>

        <ErrorMessage message={error} onDismiss={() => setError("")} />

        <div className="field">
          <label className="field-label" htmlFor="ocr-spike-file">
            Select part label image (JPG, JPEG, PNG, WebP)
          </label>
          <input
            ref={fileInputRef}
            id="ocr-spike-file"
            type="file"
            accept="image/jpeg,image/jpg,image/png,image/webp"
            onChange={handleFileChange}
            disabled={processing}
          />
        </div>

        {previewUrl && (
          <div className="stack">
            <img
              src={previewUrl}
              alt="Selected spare-part label preview"
              style={{
                maxWidth: "100%",
                maxHeight: "320px",
                objectFit: "contain",
                border: "1px solid var(--border-color)",
                borderRadius: "8px",
                padding: "8px",
              }}
            />
            <div className="row" style={{ gap: "10px" }}>
              <Button type="button" variant="primary" loading={processing} onClick={handleRunOcr}>
                {processing ? "Running PaddleOCR..." : "Run PaddleOCR"}
              </Button>
              <Button type="button" variant="secondary" disabled={processing} onClick={handleResetImage}>
                Select Another Image
              </Button>
            </div>
          </div>
        )}
      </section>

      {ocrResult && (
        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title">Extracted Raw Text</h3>
            <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              OCR time: {ocrMs} ms · Lines: {ocrResult.items?.length ?? 0}
              {ocrResult.metrics?.totalMs != null ? ` · SDK totalMs: ${Math.round(ocrResult.metrics.totalMs)} ms` : ""}
            </span>
          </div>

          <pre
            className="mono"
            style={{
              background: "var(--bg-muted, #f5f5f5)",
              padding: "12px",
              borderRadius: "6px",
              whiteSpace: "pre-wrap",
              margin: 0,
            }}
          >
            {rawText || "(No text detected)"}
          </pre>

          {ocrResult.items?.length > 0 && (
            <div className="stack" style={{ gap: "6px" }}>
              <strong style={{ fontSize: "13px" }}>Detected Lines & Scores</strong>
              {ocrResult.items.map((item, idx) => (
                <div key={idx} className="row-between" style={{ fontSize: "13px" }}>
                  <span className="mono">{item.text}</span>
                  <span style={{ color: "var(--text-muted)" }}>
                    score: {typeof item.score === "number" ? item.score.toFixed(3) : "n/a"}
                  </span>
                </div>
              ))}
            </div>
          )}

          {initSummary && (
            <details>
              <summary style={{ cursor: "pointer", fontSize: "12px", color: "var(--text-muted)" }}>
                Initialization Summary
              </summary>
              <pre className="mono" style={{ fontSize: "11px", overflowX: "auto" }}>
                {JSON.stringify(initSummary, null, 2)}
              </pre>
            </details>
          )}
        </section>
      )}
    </div>
  );
}
