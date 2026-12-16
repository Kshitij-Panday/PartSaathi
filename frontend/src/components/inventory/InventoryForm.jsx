import { useEffect, useState } from "react";
import Button from "../common/Button.jsx";

const CATEGORIES = ["BEARING", "BELT", "MOTOR", "SENSOR", "VALVE", "OTHER"];

const CATEGORY_SPEC_HINTS = {
  BEARING: [
    { key: "bore", value: "25mm" },
    { key: "outerDiameter", value: "52mm" },
    { key: "width", value: "15mm" },
    { key: "closure", value: "2RS" },
  ],
  BELT: [
    { key: "profile", value: "B" },
    { key: "insideLength", value: "42 in" },
  ],
  MOTOR: [
    { key: "power", value: "2.2kW" },
    { key: "voltage", value: "415V" },
    { key: "rpm", value: "1440" },
  ],
  SENSOR: [
    { key: "type", value: "Inductive" },
    { key: "voltage", value: "24V DC" },
    { key: "thread", value: "M12" },
  ],
  VALVE: [
    { key: "portSize", value: "1/2 BSP" },
    { key: "pressureRating", value: "10 bar" },
  ],
  OTHER: [],
};

function mapToRows(specs) {
  const entries = Object.entries(specs || {});
  if (entries.length === 0) return [{ key: "", value: "" }];
  return entries.map(([key, value]) => ({ key, value: String(value ?? "") }));
}

export default function InventoryForm({
  sellerId,
  sellerLabel,
  editingItem,
  submitting = false,
  onSubmit,
  onCancelEdit,
}) {
  const isEditing = Boolean(editingItem);

  const [partNumber, setPartNumber] = useState("");
  const [manufacturer, setManufacturer] = useState("");
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState("BEARING");
  const [quantity, setQuantity] = useState("1");
  const [price, setPrice] = useState("");
  const [specRows, setSpecRows] = useState([{ key: "", value: "" }]);
  const [localError, setLocalError] = useState("");

  useEffect(() => {
    setLocalError("");
    if (editingItem) {
      setPartNumber(editingItem.partNumber || "");
      setManufacturer(editingItem.manufacturer || "");
      setDescription(editingItem.description || "");
      setCategory(editingItem.category || "OTHER");
      setQuantity(String(editingItem.quantity ?? 0));
      setPrice(editingItem.price != null ? String(editingItem.price) : "");
      setSpecRows(mapToRows(editingItem.specifications));
    } else {
      setPartNumber("");
      setManufacturer("");
      setDescription("");
      setCategory("BEARING");
      setQuantity("1");
      setPrice("");
      setSpecRows([{ key: "", value: "" }]);
    }
  }, [editingItem]);

  function handleSpecChange(index, field, val) {
    setSpecRows((prev) =>
      prev.map((row, i) => (i === index ? { ...row, [field]: val } : row))
    );
  }

  function handleAddSpecRow() {
    setSpecRows((prev) => [...prev, { key: "", value: "" }]);
  }

  function handleRemoveSpecRow(index) {
    setSpecRows((prev) =>
      prev.length <= 1 ? [{ key: "", value: "" }] : prev.filter((_, i) => i !== index)
    );
  }

  function handleApplyTemplate() {
    const hints = CATEGORY_SPEC_HINTS[category] || [];
    if (hints.length > 0) {
      setSpecRows(hints.map((h) => ({ ...h })));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setLocalError("");

    const trimmedPart = partNumber.trim();
    if (!trimmedPart) {
      setLocalError("Part number is required.");
      return;
    }

    const parsedQty = Number(quantity);
    if (!Number.isInteger(parsedQty) || parsedQty < 0) {
      setLocalError("Quantity must be a non-negative whole number.");
      return;
    }

    let parsedPrice = null;
    if (price !== "") {
      parsedPrice = Number(price);
      if (!Number.isFinite(parsedPrice) || parsedPrice < 0) {
        setLocalError("Unit price cannot be negative.");
        return;
      }
    }

    const specifications = {};
    for (const row of specRows) {
      const k = row.key.trim();
      const v = row.value.trim();
      if (k && v) {
        specifications[k] = v;
      }
    }

    await onSubmit({
      sellerId,
      partNumber: trimmedPart,
      manufacturer: manufacturer.trim() || null,
      description: description.trim() || null,
      category,
      quantity: parsedQty,
      price: parsedPrice,
      specifications,
    });
  }

  return (
    <form className="card stack" onSubmit={handleSubmit}>
      <div className="row-between">
        <div>
          <h2 className="card-title">
            {isEditing ? `Edit Inventory Item #${editingItem.id}` : "Add Inventory Item"}
          </h2>
          <p className="card-subtitle">
            {isEditing
              ? `Updating inventory record for ${editingItem.sellerName} (Supplier #${editingItem.sellerId}).`
              : `Adding inventory record for ${sellerLabel} (Supplier #${sellerId}).`}
          </p>
        </div>
        {isEditing && (
          <Button type="button" variant="ghost" size="sm" onClick={onCancelEdit}>
            Cancel Edit
          </Button>
        )}
      </div>

      {localError && (
        <div className="alert alert-error" role="alert">
          <span>{localError}</span>
        </div>
      )}

      <div className="grid-3">
        <div className="field">
          <label className="field-label" htmlFor="inv-part-number">
            Part Number *
          </label>
          <input
            id="inv-part-number"
            type="text"
            className="input mono"
            placeholder="e.g. 6205-2RS"
            value={partNumber}
            onChange={(e) => setPartNumber(e.target.value)}
            required
          />
          <span className="field-hint">Normalized with trim &amp; uppercase on save.</span>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="inv-category">
            Component Category *
          </label>
          <select
            id="inv-category"
            className="select"
            value={category}
            onChange={(e) => setCategory(e.target.value)}
          >
            {CATEGORIES.map((cat) => (
              <option key={cat} value={cat}>
                {cat}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="inv-manufacturer">
            Manufacturer
          </label>
          <input
            id="inv-manufacturer"
            type="text"
            className="input"
            placeholder="e.g. SKF, FAG, Fenner"
            value={manufacturer}
            onChange={(e) => setManufacturer(e.target.value)}
          />
        </div>
      </div>

      <div className="grid-3">
        <div className="field">
          <label className="field-label" htmlFor="inv-quantity">
            Available Quantity *
          </label>
          <input
            id="inv-quantity"
            type="number"
            min="0"
            step="1"
            className="input tabular"
            value={quantity}
            onChange={(e) => setQuantity(e.target.value)}
            required
          />
        </div>

        <div className="field">
          <label className="field-label" htmlFor="inv-price">
            Unit Price (₹)
          </label>
          <input
            id="inv-price"
            type="number"
            min="0"
            step="0.01"
            className="input tabular"
            placeholder="Optional (e.g. 450)"
            value={price}
            onChange={(e) => setPrice(e.target.value)}
          />
        </div>

        <div className="field">
          <label className="field-label" htmlFor="inv-description">
            Description
          </label>
          <input
            id="inv-description"
            type="text"
            className="input"
            placeholder="e.g. Deep groove ball bearing"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
        </div>
      </div>

      <div className="stack" style={{ gap: "8px" }}>
        <div className="row-between">
          <span className="field-label">Technical Specifications</span>
          <div className="row" style={{ gap: "8px" }}>
            {(CATEGORY_SPEC_HINTS[category] || []).length > 0 && (
              <Button type="button" variant="ghost" size="sm" onClick={handleApplyTemplate}>
                Fill {category} Template
              </Button>
            )}
            <Button type="button" variant="secondary" size="sm" onClick={handleAddSpecRow}>
              + Add Attribute
            </Button>
          </div>
        </div>

        <div className="stack" style={{ gap: "8px" }}>
          {specRows.map((row, idx) => (
            <div key={idx} className="row" style={{ gap: "8px" }}>
              <input
                type="text"
                className="input mono"
                style={{ flex: 1, minWidth: "140px" }}
                placeholder="Attribute (e.g. bore, closure)"
                value={row.key}
                onChange={(e) => handleSpecChange(idx, "key", e.target.value)}
                aria-label={`Specification attribute ${idx + 1}`}
              />
              <input
                type="text"
                className="input"
                style={{ flex: 1, minWidth: "160px" }}
                placeholder="Value (e.g. 25mm, 2RS)"
                value={row.value}
                onChange={(e) => handleSpecChange(idx, "value", e.target.value)}
                aria-label={`Specification value ${idx + 1}`}
              />
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => handleRemoveSpecRow(idx)}
              >
                Remove
              </Button>
            </div>
          ))}
        </div>
      </div>

      <div className="row" style={{ justifyContent: "flex-end" }}>
        <Button type="submit" variant="primary" loading={submitting}>
          {isEditing ? "Save Inventory Changes" : "Add Inventory Item"}
        </Button>
      </div>
    </form>
  );
}
