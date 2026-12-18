import { useState } from "react";
import PartLabelOcrInput from "../sos/PartLabelOcrInput.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { SearchIcon, SosBoltIcon } from "../common/Icons.jsx";
import LoadingSpinner from "../common/LoadingSpinner.jsx";
import StockStatusBadge from "./StockStatusBadge.jsx";

const isExact = (item) => item.classification === "EXACT";

const EXAMPLE_PARTS = ["6205-2RS", "6205-ZZ", "B-42 BELT"];

export default function InventorySearch({
  initialQuery = "",
  search,
  hasSearched = false,
  loading = false,
  onSearch,
  onRaiseSosForPart,
}) {
  const [query, setQuery] = useState(initialQuery);
  const [manufacturer, setManufacturer] = useState("");
  const [category, setCategory] = useState("");
  const results = search?.results.filter(item => !item.evidence) ?? [];
  const activeSearchedPart = search?.identifiers.length === 1 ? search.identifiers[0] : "";
  const hasExact = results.some(isExact);
  const status = {
    RANKED: "Description ranking on · Check dimensions and fit before selecting a part.",
    DISABLED: "Searching by part number, keywords and specifications.",
    UNAVAILABLE: "AI ranking unavailable. Showing part number, keyword and specification matches.",
    NOT_NEEDED: "Searched by part number and inventory rules.",
  };

  function handleSubmit(event) {
    event.preventDefault();
    if (!query.trim()) return;
    onSearch(query.trim(), manufacturer.trim(), category);
  }

  function handleQuickPick(part) {
    setQuery(part);
    onSearch(part, manufacturer.trim(), category);
  }

  return (
    <section className="card stack">
      <div className="row-between">
        <div>
          <h2 className="card-title">Search Available Supplier Inventory</h2>
          <p className="card-subtitle">
            Enter a part number, description or specification. Only available stock is shown.
            Supplier names stay hidden until you accept an offer.
          </p>
        </div>
      </div>

      <form className="row" style={{ flexWrap: "wrap" }} onSubmit={handleSubmit}>
        <label className="sr-only" htmlFor="inventory-search-part">
          Part number or description
        </label>
        <input
          id="inventory-search-part"
          type="text"
          className="input"
          style={{ flex: "2 1 275px" }}
          maxLength={256}
          placeholder="6205-2RS or sealed bearing for a motor"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
        <input className="input" aria-label="Manufacturer filter" placeholder="Manufacturer"
          style={{ flex: "1 1 140px" }} maxLength={120} value={manufacturer}
          onChange={event => setManufacturer(event.target.value)} />
        <select className="input" aria-label="Category filter" style={{ flex: "1 1 135px" }}
          value={category} onChange={event => setCategory(event.target.value)}>
          <option value="">All categories</option>
          {["Bearing", "Belt", "Motor", "Sensor", "Valve", "Other"].map(label =>
            <option key={label} value={label.toUpperCase()}>{label}</option>)}
        </select>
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

      <details>
        <summary className="field-label" style={{ cursor: "pointer" }}>Search from a label photo</summary>
        <PartLabelOcrInput forSearch disabled={loading} onApplyConfirmedText={setQuery} />
      </details>
      {hasSearched && !loading && (
        <div className="stack" role="status">
          <strong>Results for “{initialQuery}”</strong>
          <span className="field-hint">{status[search.semanticStatus]}</span>
          {hasExact && onRaiseSosForPart && (
            <span className="field-hint">An SOS requests the part number across suppliers. Confirm specifications and manufacturer before accepting a quote.</span>
          )}
          {results.length > 0 && !hasExact && (
            <div className="alert alert-info">
              Related products have no verified fit. Review a part number and search it separately before raising an SOS.
            </div>
          )}
        </div>
      )}
      {loading ? (
        <LoadingSpinner label="Searching available inventory..." />
      ) : !hasSearched ? null : results.length === 0 ? (
        <EmptyState
          icon={<SearchIcon size={20} />}
          title={search.results.length ? "No exact stock matches your filters" : "No available stock matches this search"}
          description="Check the identifier, filters and units. Only active stock with positive quantity is included."
          action={
            onRaiseSosForPart && activeSearchedPart && !manufacturer && !category && initialQuery.toUpperCase() === activeSearchedPart ? (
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
                <th>Match</th>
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
                <tr key={item.sellerName + "/" + item.partNumber}>
                  <td>
                    <strong>{item.sellerName}</strong>
                  </td>
                  <td className="mono">
                    <strong>{item.partNumber}</strong>
                    <div className="field-hint">{item.description}</div>
                  </td>
                  <td>
                    <StatusBadge variant={isExact(item) ? "exact" : "neutral"}>
                      {isExact(item) ? "Exact match" : "Related · fit unverified"}
                    </StatusBadge>
                    <div className="field-hint">{item.reason}</div>
                    {item.matched.length > 0 && <div>Matched · {item.matched.join(", ")}</div>}
                    {item.unknown.length > 0 && <strong>Unknown · {item.unknown.join(", ")}</strong>}
                    {isExact(item) && !item.approvalRequired && onRaiseSosForPart && !item.unknown.length && (
                      <Button variant="sos" size="sm" onClick={() => onRaiseSosForPart(item.partNumber)}>
                        <SosBoltIcon size={15} /> Raise SOS for {item.partNumber}
                      </Button>
                    )}
                    {!isExact(item) && !item.unknown.length && <Button variant="secondary" size="sm" onClick={() => handleQuickPick(item.partNumber)}>
                      Check part number
                    </Button>}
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
                      active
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
