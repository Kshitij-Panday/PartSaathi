export default function EmptyState({ icon, title, description, action }) {
  return (
    <div className="card empty-state">
      {icon && <div className="empty-state-icon">{icon}</div>}
      <h3 style={{ fontSize: "16px", fontWeight: 700 }}>{title}</h3>
      {description && (
        <p style={{ fontSize: "13px", color: "var(--text-muted)", maxWidth: "440px" }}>
          {description}
        </p>
      )}
      {action && <div style={{ marginTop: "6px" }}>{action}</div>}
    </div>
  );
}
