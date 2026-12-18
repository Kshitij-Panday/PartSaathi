import { useState } from "react";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { AlertIcon, CheckCircleIcon, ShieldIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import StockStatusBadge from "./StockStatusBadge.jsx";

function classificationBadge(classification) {
  if (classification === "VERIFIED_EQUIVALENT") {
    return <StatusBadge variant="accepted">Verified Equivalent</StatusBadge>;
  }
  return (
    <StatusBadge variant="demo">
      Potential Functional Alternative ({classification || "POTENTIAL_FUNCTIONAL_ALTERNATIVE"})
    </StatusBadge>
  );
}

function decisionBadge(decision) {
  if (decision === "APPROVE") {
    return <StatusBadge variant="yes">Technician-Approved Potential Alternative</StatusBadge>;
  }
  if (decision === "REJECT") {
    return <StatusBadge variant="no">Technician Rejected</StatusBadge>;
  }
  return <StatusBadge variant="repair">Pending Technician Review</StatusBadge>;
}

function SosMatchDecisionPanel({ match, requestClosed, submitting, onDecide }) {
  const [notes, setNotes] = useState(match.decisionNotes || "");

  if (!match.approvalRequired) {
    return (
      <div className="alert alert-info">
        <span>
          This match is classified as <strong>{match.classification}</strong> and does not require separate technician approval.
        </span>
      </div>
    );
  }

  return (
    <div
      className="stack"
      style={{
        padding: "12px",
        borderRadius: "var(--radius-md)",
        border: "1px solid var(--warning-border)",
        backgroundColor: "var(--warning-50)",
      }}
    >
      <div className="row-between">
        <div className="row" style={{ gap: "8px" }}>
          <ShieldIcon size={16} />
          <strong>Technician Review Decision</strong>
          {!IS_JUDGE_MODE && <StatusBadge variant="demo">Demo / Development Only</StatusBadge>}
        </div>
        {decisionBadge(match.technicianDecision)}
      </div>

      <p className="field-hint" style={{ color: "var(--text-secondary)" }}>
        A potential functional alternative is held from SOS dispatch and offer acceptance until a technician explicitly approves it for this specific request. Approval does not reclassify the part as a globally verified equivalent.
      </p>

      {match.decidedAt && (
        <div className="field-hint">
          Last decision recorded at {new Date(match.decidedAt).toLocaleString()}
          {match.decisionNotes ? ` · Notes: "${match.decisionNotes}"` : ""}
        </div>
      )}

      {!requestClosed && (
        <div className="row" style={{ gap: "8px" }}>
          <input
            type="text"
            className="input"
            style={{ flex: 1, minWidth: "220px", backgroundColor: "var(--bg-surface)" }}
            placeholder="Technical review notes (e.g. Dry enclosure verified)"
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
          />
          <Button
            size="sm"
            variant="success"
            loading={submitting}
            onClick={() => onDecide(match.matchId, "APPROVE", notes)}
          >
            <CheckCircleIcon size={15} />
            Approve Alternative
          </Button>
          <Button
            size="sm"
            variant="danger"
            loading={submitting}
            onClick={() => onDecide(match.matchId, "REJECT", notes)}
          >
            Reject Alternative
          </Button>
        </div>
      )}
    </div>
  );
}

export default function AlternativeComparison({
  requestedPart,
  alternatives = [],
  sosMatches = null,
  sosClosed = false,
  submitting = false,
  onDecideMatch,
}) {
  // Mode 1: SOS-specific matches with technician Approve/Reject workflow
  if (Array.isArray(sosMatches)) {
    if (sosMatches.length === 0) {
      return null;
    }

    return (
      <section className="card stack">
        <div className="row-between">
          <div>
            <h2 className="card-title">Alternative Recommendations &amp; Technician Review</h2>
            <p className="card-subtitle">
              Requested component: <strong className="mono">{requestedPart}</strong> · Alternatives compare technical specification differences and require explicit per-SOS technician approval when flagged.
            </p>
          </div>
        </div>

        <div className="stack">
          {sosMatches.map((match) => (
            <div
              key={match.matchId}
              className="card stack"
              style={{ borderColor: "var(--border-strong)" }}
            >
              <div className="row-between">
                <div className="row" style={{ gap: "8px" }}>
                  <strong className="mono" style={{ fontSize: "15px" }}>
                    {requestedPart} → {match.matchedPartNumber}
                  </strong>
                  {classificationBadge(match.classification)}
                  {match.technicianDecision === "APPROVE" ? (
                    <StatusBadge variant="yes">
                      Technician-Approved Potential Alternative
                    </StatusBadge>
                  ) : (
                    match.approvalRequired && (
                      <StatusBadge variant="repair">Approval Required</StatusBadge>
                    )
                  )}
                </div>
                <span className="field-hint tabular">
                  {match.sellerName} · {match.km} km · Credibility {match.credibility}
                </span>
              </div>

              <div className="alert alert-warning" style={{ padding: "10px 12px" }}>
                <div className="row" style={{ gap: "8px" }}>
                  <AlertIcon size={16} />
                  <span>
                    <strong>Technical Review Note:</strong>{" "}
                    {match.evidenceReference ||
                      "Listed in the compatibility catalogue with application-specific differences."}
                    {match.verificationStatus && (
                      <>
                        {" "}
                        · Verification status:{" "}
                        <code className="mono">{match.verificationStatus}</code>
                      </>
                    )}
                  </span>
                </div>
              </div>

              <div className="grid-2">
                <div className="stack" style={{ gap: "6px" }}>
                  <span className="field-label">Supplier Part Specifications</span>
                  <div className="field-hint">
                    Manufacturer: <strong>{match.manufacturer || "Unspecified"}</strong>
                    {match.description ? ` · ${match.description}` : ""}
                  </div>
                  <div className="chip-row" style={{ gap: "6px" }}>
                    {Object.entries(match.specifications || {}).map(([k, v]) => (
                      <span key={k} className="badge badge-neutral mono">
                        {k}: {v}
                      </span>
                    ))}
                    {Object.keys(match.specifications || {}).length === 0 && (
                      <span className="field-hint">No additional specs recorded.</span>
                    )}
                  </div>
                </div>

                <div className="stack" style={{ gap: "6px" }}>
                  <span className="field-label">Required Technical Checks</span>
                  {(match.requiredChecks || []).length === 0 ? (
                    <span className="field-hint">No extra manual checks listed.</span>
                  ) : (
                    <ul style={{ margin: 0, paddingLeft: "18px", fontSize: "13px" }}>
                      {match.requiredChecks.map((chk, idx) => (
                        <li key={idx}>{chk}</li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>

              {(match.specificationDifferences || []).length > 0 && (
                <div className="table-wrap">
                  <table className="table">
                    <thead>
                      <tr>
                        <th>Attribute</th>
                        <th>Requested ({requestedPart})</th>
                        <th>Proposed Alternative ({match.matchedPartNumber})</th>
                      </tr>
                    </thead>
                    <tbody>
                      {match.specificationDifferences.map((diff, idx) => (
                        <tr key={idx}>
                          <td className="mono">{diff.attribute}</td>
                          <td>{diff.requested}</td>
                          <td>
                            <strong>{diff.alternative}</strong>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              {onDecideMatch && (
                <SosMatchDecisionPanel
                  match={match}
                  requestClosed={sosClosed}
                  submitting={submitting}
                  onDecide={onDecideMatch}
                />
              )}
            </div>
          ))}
        </div>
      </section>
    );
  }

  // Mode 2: Catalogue + inventory alternative discovery
  if (!requestedPart) {
    return null;
  }

  return (
    <section className="card stack">
      <div>
        <h2 className="card-title">
          Alternative Spare-Part Discovery for <span className="mono">{requestedPart}</span>
        </h2>
        <p className="card-subtitle">
          Incompatible components are excluded automatically. Potential functional alternatives highlight specification differences and require technician review on the SOS request before dispatch.
        </p>
      </div>

      {alternatives.length === 0 ? (
        <EmptyState
          icon={<ShieldIcon size={20} />}
          title="No compatible alternatives recorded in catalogue"
          description={`No VERIFIED_EQUIVALENT or POTENTIAL_FUNCTIONAL_ALTERNATIVE entries exist for ${requestedPart}.`}
        />
      ) : (
        <div className="stack">
          {alternatives.map((alt) => (
            <div
              key={alt.partNumber}
              className="card stack"
              style={{ borderColor: "var(--border-strong)" }}
            >
              <div className="row-between">
                <div className="row" style={{ gap: "8px" }}>
                  <strong className="mono" style={{ fontSize: "15px" }}>
                    {requestedPart} → {alt.partNumber}
                  </strong>
                  <span className="badge badge-neutral">{alt.category}</span>
                  {classificationBadge(alt.classification)}
                  {alt.approvalRequired && (
                    <StatusBadge variant="repair">Technician Approval Required</StatusBadge>
                  )}
                </div>
                <span className="field-hint mono">{alt.verificationStatus}</span>
              </div>

              <div className="alert alert-warning" style={{ padding: "10px 12px" }}>
                <span>
                  <strong>Technical Rationale:</strong>{" "}
                  {alt.evidenceReference || "Potential functional alternative requiring application check."}
                </span>
              </div>

              {(alt.specificationDifferences || []).length > 0 && (
                <div className="table-wrap">
                  <table className="table">
                    <thead>
                      <tr>
                        <th>Specification Attribute</th>
                        <th>Requested ({requestedPart})</th>
                        <th>Alternative ({alt.partNumber})</th>
                      </tr>
                    </thead>
                    <tbody>
                      {alt.specificationDifferences.map((diff, idx) => (
                        <tr key={idx}>
                          <td className="mono">{diff.attribute}</td>
                          <td>{diff.requested}</td>
                          <td>
                            <strong>{diff.alternative}</strong>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              {(alt.requiredChecks || []).length > 0 && (
                <div className="stack" style={{ gap: "4px" }}>
                  <span className="field-label">Required Engineering Checks</span>
                  <ul style={{ margin: 0, paddingLeft: "18px", fontSize: "13px" }}>
                    {alt.requiredChecks.map((chk, idx) => (
                      <li key={idx}>{chk}</li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="stack" style={{ gap: "6px" }}>
                <span className="field-label">
                  Available Masked Supplier Stock ({(alt.availableInventory || []).length})
                </span>
                {(alt.availableInventory || []).length === 0 ? (
                  <span className="field-hint">
                    No active supplier stock currently available for {alt.partNumber}.
                  </span>
                ) : (
                  <div className="table-wrap">
                    <table className="table">
                      <thead>
                        <tr>
                          <th>Supplier (Masked)</th>
                          <th>Manufacturer</th>
                          <th>Specs</th>
                          <th>Qty</th>
                          <th>Unit Price</th>
                          <th>Status</th>
                        </tr>
                      </thead>
                      <tbody>
                        {alt.availableInventory.map((stock) => (
                          <tr key={stock.inventoryId ?? stock.sellerName}>
                            <td>
                              <strong>{stock.sellerName}</strong>
                            </td>
                            <td>{stock.manufacturer || "—"}<div className="field-hint">{stock.description}</div>
                              {stock.unknown?.length > 0 && <strong>Unknown · {stock.unknown.join(", ")}</strong>}
                            </td>
                            <td>
                              <div className="chip-row" style={{ gap: "4px" }}>
                                {Object.entries(stock.specifications || {}).map(([k, v]) => (
                                  <span
                                    key={k}
                                    className="badge badge-neutral mono"
                                    style={{ fontSize: "11px" }}
                                  >
                                    {k}: {v}
                                  </span>
                                ))}
                              </div>
                            </td>
                            <td className="tabular">{stock.quantity}</td>
                            <td className="tabular">
                              {stock.price != null ? `₹${Number(stock.price).toFixed(2)}` : "—"}
                            </td>
                            <td>
                              <StockStatusBadge
                                status={stock.stockStatus}
                                quantity={stock.quantity}
                                active
                              />
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
