import SosForm from "../components/sos/SosForm.jsx";
import { IS_JUDGE_MODE } from "../config/appMode.js";

export default function NewSos({
  submitting,
  error,
  prefillPart,
  onClearError,
  onCreateSos,
  onCreated,
}) {
  async function handleSubmit(payload) {
    try {
      const created = await onCreateSos(payload);
      if (created && onCreated) {
        onCreated(created);
      }
    } catch {
      // Error state is handled in useSos and displayed by SosForm.
    }
  }

  return (
    <div className="stack" style={{ maxWidth: "760px" }}>
      <SosForm
        submitting={submitting}
        error={error}
        initialText={prefillPart || ""}
        onClearError={onClearError}
        onSubmit={handleSubmit}
      />

      <section className="card stack">
        <h3 className="card-title">What Happens Next</h3>
        <div className="grid-3">
          <div>
            <strong style={{ fontSize: "13px" }}>1. Part Identification</strong>
            <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "4px" }}>
              Your requirement is parsed for standard part codes and matched against{" "}
              {IS_JUDGE_MODE ? "available supplier inventory." : "persistent supplier inventory."}
            </p>
          </div>
          <div>
            <strong style={{ fontSize: "13px" }}>2. Wave 1 Dispatch</strong>
            <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "4px" }}>
              Up to 3 suppliers (exact stock, verified equivalents, and repair routes) are unlocked immediately; potential alternatives await technician review.
            </p>
          </div>
          <div>
            <strong style={{ fontSize: "13px" }}>3. Live Workspace</strong>
            <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "4px" }}>
              You will be taken straight to the Active SOS Workspace with the request ID and identified part.
            </p>
          </div>
        </div>
      </section>
    </div>
  );
}
