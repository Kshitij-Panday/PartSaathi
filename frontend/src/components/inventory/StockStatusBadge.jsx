import StatusBadge from "../common/StatusBadge.jsx";

const STATUS_CONFIG = {
  IN_STOCK: { variant: "yes", label: "In Stock" },
  LOW_STOCK: { variant: "demo", label: "Low Stock" },
  OUT_OF_STOCK: { variant: "no", label: "Out of Stock" },
  INACTIVE: { variant: "neutral", label: "Inactive" },
};

export default function StockStatusBadge({ status, quantity, active = true }) {
  const resolved =
    status ||
    (!active
      ? "INACTIVE"
      : quantity <= 0
        ? "OUT_OF_STOCK"
        : quantity <= 5
          ? "LOW_STOCK"
          : "IN_STOCK");
  const cfg = STATUS_CONFIG[resolved] || STATUS_CONFIG.IN_STOCK;
  return <StatusBadge variant={cfg.variant}>{cfg.label}</StatusBadge>;
}
