import SosForm from "../components/sos/SosForm.jsx";

export default function NewSos({ submitting, error, onClearError, onCreateSos, onCreated }) {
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
        onClearError={onClearError}
        onSubmit={handleSubmit}
      />

      <section className="card stack">
        <h3 className="card-title">What Happens Next</h3>
        <div className="grid-3">
          <div>
            <strong style={{ fontSize: "13px" }}>1. Part Extraction</strong>
            <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "4px" }}>
              Your message is parsed for standard part codes and matched against local sample sellers.
            </p>
          </div>
          <div>
            <strong style={{ fontSize: "13px" }}>2. Wave 1 Dispatch</strong>
            <p style={{ fontSize: "12px", color: "var(--text-muted)", marginTop: "4px" }}>
              Up to 3 sellers (best of exact, equivalent, and repair routes) are returned immediately.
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
