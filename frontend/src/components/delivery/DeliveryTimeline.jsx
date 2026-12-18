const STEPS = [
  { key: "PICKUP_PENDING", label: "Pickup Pending" },
  { key: "READY_FOR_PICKUP", label: "Ready for Pickup" },
  { key: "PICKED_UP", label: "Picked Up" },
  { key: "IN_TRANSIT", label: "In Transit" },
  { key: "ARRIVED", label: "Arrived" },
  { key: "DELIVERED", label: "Delivered" },
];

export default function DeliveryTimeline({ status, method }) {
  if (status === "CANCELLED") {
    return (
      <div className="alert alert-error" role="status">
        <strong>Delivery Cancelled</strong> — This delivery was cancelled and cannot be restarted.
      </div>
    );
  }

  const visibleSteps =
    method === "BUYER_PICKUP"
      ? STEPS.filter((s) => s.key === "PICKUP_PENDING" || s.key === "READY_FOR_PICKUP" || s.key === "DELIVERED")
      : STEPS;

  const currentIndex = visibleSteps.findIndex((s) => s.key === status);

  return (
    <div
      style={{
        display: "grid",
        gridTemplateColumns: "repeat(auto-fit, minmax(110px, 1fr))",
        gap: "8px",
      }}
      aria-label="Delivery status timeline"
    >
      {visibleSteps.map((step, idx) => {
        const done = currentIndex > idx || status === "DELIVERED";
        const active = currentIndex === idx && status !== "DELIVERED";
        const borderColor = done
          ? "var(--success, #16a34a)"
          : active
            ? "var(--primary, #2563eb)"
            : "var(--border, #d1d5db)";
        const bg = done
          ? "rgba(22, 163, 74, 0.08)"
          : active
            ? "rgba(37, 99, 235, 0.08)"
            : "transparent";

        return (
          <div
            key={step.key}
            style={{
              padding: "8px 10px",
              borderRadius: "8px",
              border: `1.5px solid ${borderColor}`,
              background: bg,
              fontSize: "12px",
            }}
          >
            <div style={{ fontWeight: 600, color: done ? "#15803d" : active ? "#1d4ed8" : "var(--text-muted)" }}>
              {idx + 1}. {step.label}
            </div>
          </div>
        );
      })}
    </div>
  );
}
