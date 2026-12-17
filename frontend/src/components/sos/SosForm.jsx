import { useState } from "react";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import Button from "../common/Button.jsx";
import ErrorMessage from "../common/ErrorMessage.jsx";
import { AlertIcon, SosBoltIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import PartLabelOcrInput from "./PartLabelOcrInput.jsx";

const DEFAULT_SOS_TEXT = "Need SKF bearing 6205-2RS urgently.";

const EXAMPLE_PARTS = [
  DEFAULT_SOS_TEXT,
  "Need a replacement proximity sensor.",
  "Need an industrial motor belt.",
];

export default function SosForm({ submitting, error, initialText = "", onClearError, onSubmit }) {
  const [text, setText] = useState(() => initialText.trim() || DEFAULT_SOS_TEXT);
  const [validationError, setValidationError] = useState("");

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) return;

    const trimmed = text.trim();
    if (!trimmed) {
      setValidationError("Enter a part description or part number before raising an SOS.");
      return;
    }

    setValidationError("");
    if (onClearError) onClearError();
    await onSubmit({ text: trimmed });
  }

  return (
    <form className="card stack" onSubmit={handleSubmit} noValidate>
      <div className="card-header" style={{ marginBottom: "4px" }}>
        <div>
          <div className="row" style={{ marginBottom: "6px" }}>
            <StatusBadge variant="active">
              <AlertIcon size={13} />
              EMERGENCY PRIORITY · Line-Down Dispatch
            </StatusBadge>
          </div>
          <h2 className="card-title">Describe the Missing Spare Part</h2>
          <p className="card-subtitle">
            PartSaathi identifies the spare part and dispatches Wave 1 across exact inventory, verified equivalents, and repair routes.
          </p>
        </div>
      </div>

      <ErrorMessage
        message={validationError || error}
        onDismiss={() => {
          setValidationError("");
          if (onClearError) onClearError();
        }}
      />

      <PartLabelOcrInput
        disabled={submitting}
        onApplyConfirmedText={(confirmedText) => {
          setText(confirmedText);
          setValidationError("");
        }}
      />

      <div className="field">
        <label className="field-label" htmlFor="sos-part-input">
          Spare-part requirement (manual entry or confirmed OCR)
        </label>
        <textarea
          id="sos-part-input"
          className="textarea"
          value={text}
          onChange={(e) => {
            setText(e.target.value);
            if (validationError) setValidationError("");
          }}
          placeholder="e.g. Need SKF bearing 6205-2RS urgently."
          disabled={submitting}
        />
        <span className="field-hint">
          Include a part code (such as 6205-2RS or B-42 BELT) or a plain description.
        </span>
      </div>

      <div className="field">
        <span className="field-label">Example descriptions</span>
        <div className="chip-row">
          {EXAMPLE_PARTS.map((example) => (
            <button
              key={example}
              type="button"
              className="chip"
              disabled={submitting}
              onClick={() => {
                setText(example);
                setValidationError("");
              }}
            >
              {example}
            </button>
          ))}
        </div>
      </div>

      <div className="row-between" style={{ paddingTop: "6px" }}>
        <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
          {IS_JUDGE_MODE ? (
            "Matches nearby supplier inventory and opens timed supplier waves"
          ) : (
            <>
              Submits directly to <code className="mono">POST /sos</code>
            </>
          )}
        </span>
        <Button type="submit" variant="sos" size="lg" loading={submitting}>
          <SosBoltIcon size={17} />
          {submitting ? "Dispatching SOS..." : "Raise Emergency SOS"}
        </Button>
      </div>
    </form>
  );
}
