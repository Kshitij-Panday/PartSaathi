import { useState } from "react";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { SearchIcon, SosBoltIcon } from "../common/Icons.jsx";
import LoadingSpinner from "../common/LoadingSpinner.jsx";
import StockStatusBadge from "./StockStatusBadge.jsx";

const EXAMPLE_PARTS = ["6205-2RS", "6205-ZZ", "B-42 BELT"];

export default function InventorySearch({
  initialQuery = "",
  results = [],
  hasSearched = false,
  loading = false,
  onSearch,
  onRaiseSosForPart,
}) {
  const [query, setQuery] = useState(initialQuery);
  const activeSearchedPart = initialQuery.trim();

  function handleSubmit(event) {
    event.preventDefault();
    if (!query.trim()) return;
    onSearch(query.trim());
  }

  function handleQuickPick(part) {
    setQuery(part);
    onSearch(part);
  }

  return (
    <section className="card stack">
      <div className="row-between">
        <div>
          <h2 className="card-title">Search Available Supplier Inventory</h2>
          <p className="card-subtitle">
            {IS_JUDGE_MODE ? (
              "Searches active, in-stock supplier inventory. Supplier names remain masked until SOS offer acceptance."
            ) : (
              <>
                Queries active, in-stock records (<code className="mono">GET /inventory/search</code>). Supplier names remain masked until SOS offer acceptance.
              </>
            )}
          </p>
        </div>
      </div>

      <form className="row" onSubmit={handleSubmit}>
        <label className="sr-only" htmlFor="inventory-search-part">
          Part Number
        </label>
        <input
          id="inventory-search-part"
          type="text"
          className="input mono"
          style={{ maxWidth: "320px" }}
          placeholder="Enter part number (e.g. 6205-2RS)"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
        <Button type="submit" variant="primary" loading={loading} disabled={!query.trim()}>
          <SearchIcon size={16} />
          Search Exact &amp; Alternatives
        </Button>
      </form>

      <div className="chip-row">
        <span className="field-hint" style={{ alignSelf: "center" }}>
          Quick search:
        </span>
        {EXAMPLE_PARTS.map((part) => (
          <button
            key={part}
            type="button"
            className="chip mono"
            onClick={() => handleQuickPick(part)}
          >
            {part}
          </button>
        ))}
      </div>

      {loading ? (
        <LoadingSpinner label="Searching available inventory..." />
      ) : !hasSearched ? null : results.length === 0 ? (
        <EmptyState
          icon={<SearchIcon size={20} />}
          title="No active available stock for this exact part"
          description="Inactive and zero-quantity records are excluded from buyer availability search. Review discovered alternatives below or raise an SOS."
          action={
            onRaiseSosForPart && activeSearchedPart ? (
              <Button variant="sos" size="sm" onClick={() => onRaiseSosForPart(activeSearchedPart)}>
                <SosBoltIcon size={15} />
                Raise SOS for {activeSearchedPart.toUpperCase()}
              </Button>
            ) : null
          }
        />
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th>Supplier (Masked)</th>
                <th>Part Number</th>
                <th>Category</th>
                <th>Manufacturer</th>
                <th>Specifications</th>
                <th>Available Qty</th>
                <th>Unit Price</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {results.map((item) => (
                <tr key={item.id}>
                  <td>
                    <strong>{item.sellerName}</strong>
                  </td>
                  <td className="mono">
                    <strong>{item.normalizedPartNumber}</strong>
                  </td>
                  <td>
                    <span className="badge badge-neutral">{item.category}</span>
                  </td>
                  <td>{item.manufacturer || "—"}</td>
                  <td>
                    <div className="chip-row" style={{ gap: "4px" }}>
                      {Object.entries(item.specifications || {}).map(([k, v]) => (
                        <span key={k} className="badge badge-neutral mono" style={{ fontSize: "11px" }}>
                          {k}: {v}
                        </span>
                      ))}
                      {Object.keys(item.specifications || {}).length === 0 && (
                        <span className="field-hint">—</span>
                      )}
                    </div>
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
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
