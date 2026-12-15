export default function LoadingSpinner({ label = "Loading..." }) {
  return (
    <div className="row" role="status" aria-live="polite" style={{ color: "var(--text-secondary)" }}>
      <span className="spinner spinner-lg" aria-hidden="true" />
      <span>{label}</span>
    </div>
  );
}
