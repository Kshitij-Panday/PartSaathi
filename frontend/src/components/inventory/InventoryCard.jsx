export default function InventoryCard({ items = [] }) {
  const totalItems = items.length;
  const activeItems = items.filter((i) => i.active);
  const availableStockCount = activeItems.filter((i) => i.quantity > 0).length;
  const totalUnits = activeItems.reduce((sum, i) => sum + (Number(i.quantity) || 0), 0);
  const lowStockCount = activeItems.filter((i) => i.quantity >= 1 && i.quantity <= 5).length;
  const outOrInactiveCount = items.filter((i) => !i.active || i.quantity === 0).length;

  return (
    <section className="grid-4" aria-label="Inventory summary metrics">
      <div className="card stack" style={{ gap: "4px" }}>
        <span className="field-hint">Total Inventory Items</span>
        <strong className="tabular" style={{ fontSize: "24px", color: "var(--text-primary)" }}>
          {totalItems}
        </strong>
        <span className="field-hint">Active &amp; tracked lines</span>
      </div>

      <div className="card stack" style={{ gap: "4px" }}>
        <span className="field-hint">Available Stock Lines</span>
        <strong className="tabular" style={{ fontSize: "24px", color: "var(--success-700)" }}>
          {availableStockCount}
        </strong>
        <span className="field-hint tabular">{totalUnits} total active units</span>
      </div>

      <div className="card stack" style={{ gap: "4px" }}>
        <span className="field-hint">Low-Stock Items (1–5)</span>
        <strong className="tabular" style={{ fontSize: "24px", color: "var(--warning-700)" }}>
          {lowStockCount}
        </strong>
        <span className="field-hint">Reorder / watch threshold</span>
      </div>

      <div className="card stack" style={{ gap: "4px" }}>
        <span className="field-hint">Out-of-Stock / Inactive</span>
        <strong className="tabular" style={{ fontSize: "24px", color: "var(--danger-700)" }}>
          {outOrInactiveCount}
        </strong>
        <span className="field-hint">Excluded from buyer search</span>
      </div>
    </section>
  );
}
