import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { PackageIcon } from "../common/Icons.jsx";
import StockStatusBadge from "./StockStatusBadge.jsx";

function formatTimestamp(iso) {
  if (!iso) return "—";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString();
}

export default function InventoryTable({
  items = [],
  submitting = false,
  onEdit,
  onRequestDeactivate,
  onReactivate,
}) {
  if (!items.length) {
    return (
      <EmptyState
        icon={<PackageIcon size={22} />}
        title="No inventory items found"
        description="Add a spare part above for the selected demo seller, or enable 'Include inactive' if parts were previously deactivated."
      />
    );
  }

  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr>
            <th>Part Number</th>
            <th>Category</th>
            <th>Manufacturer &amp; Description</th>
            <th>Specifications</th>
            <th>Qty</th>
            <th>Unit Price</th>
            <th>Status</th>
            <th>Updated</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => {
            const specEntries = Object.entries(item.specifications || {});
            return (
              <tr key={item.id} style={!item.active ? { opacity: 0.72 } : undefined}>
                <td>
                  <div className="stack" style={{ gap: "2px" }}>
                    <strong className="mono">{item.normalizedPartNumber}</strong>
                    <span className="field-hint tabular">ID #{item.id}</span>
                  </div>
                </td>
                <td>
                  <span className="badge badge-neutral">{item.category}</span>
                </td>
                <td>
                  <div className="stack" style={{ gap: "2px" }}>
                    <span>{item.manufacturer || "—"}</span>
                    {item.description && (
                      <span className="field-hint">{item.description}</span>
                    )}
                  </div>
                </td>
                <td>
                  {specEntries.length === 0 ? (
                    <span className="field-hint">—</span>
                  ) : (
                    <div className="chip-row" style={{ gap: "4px" }}>
                      {specEntries.map(([k, v]) => (
                        <span key={k} className="badge badge-neutral mono" style={{ fontSize: "11px" }}>
                          {k}: {v}
                        </span>
                      ))}
                    </div>
                  )}
                </td>
                <td className="tabular">
                  <strong>{item.quantity}</strong>
                </td>
                <td className="tabular">
                  {item.price != null ? `₹${Number(item.price).toFixed(2)}` : "—"}
                </td>
                <td>
                  <StockStatusBadge
                    status={item.stockStatus}
                    quantity={item.quantity}
                    active={item.active}
                  />
                </td>
                <td className="field-hint" style={{ whiteSpace: "nowrap" }}>
                  {formatTimestamp(item.updatedAt)}
                </td>
                <td>
                  <div className="row" style={{ gap: "6px", flexWrap: "nowrap" }}>
                    <Button
                      size="sm"
                      variant="secondary"
                      disabled={submitting}
                      onClick={() => onEdit(item)}
                    >
                      Edit
                    </Button>
                    {item.active ? (
                      <Button
                        size="sm"
                        variant="danger"
                        disabled={submitting}
                        onClick={() => onRequestDeactivate(item)}
                      >
                        Deactivate
                      </Button>
                    ) : (
                      <Button
                        size="sm"
                        variant="success"
                        disabled={submitting}
                        onClick={() => onReactivate(item)}
                      >
                        Reactivate
                      </Button>
                    )}
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
