import { useEffect, useRef, useState } from "react";
import Button from "../components/common/Button.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import { RefreshIcon } from "../components/common/Icons.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import AlternativeComparison from "../components/inventory/AlternativeComparison.jsx";
import InventorySearch from "../components/inventory/InventorySearch.jsx";
import { IS_JUDGE_MODE } from "../config/appMode.js";
import {
  searchParts,
  getSosAlternatives,
  submitTechnicianDecision,
} from "../services/inventoryApi.js";

import { useAccount } from "../auth/Account.jsx";

export default function InventorySearchPage({
  activeRequest,
  onRefreshSos,
  onNavigate,
}) {
  const { role } = useAccount();
  const [searchedPart, setSearchedPart] = useState("");
  const [search, setSearch] = useState(null);
  const [altResponse, setAltResponse] = useState(null);
  const [loadingSearch, setLoadingSearch] = useState(false);
  const [hasSearched, setHasSearched] = useState(false);
  const searchRequestIdRef = useRef(0);

  const [sosIdInput, setSosIdInput] = useState(
    activeRequest?.id ? String(activeRequest.id) : ""
  );
  const [sosAlts, setSosAlts] = useState(null);
  const [loadingSosAlts, setLoadingSosAlts] = useState(false);
  const [submittingDecision, setSubmittingDecision] = useState(false);
  const [feedback, setFeedback] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    if (activeRequest?.id && !sosIdInput) {
      setSosIdInput(String(activeRequest.id));
    }
  }, [activeRequest?.id, sosIdInput]);

  async function handlePartSearch(partNumber, manufacturer, category) {
    const trimmedPart = partNumber.trim();
    if (!trimmedPart) return;
    const requestId = ++searchRequestIdRef.current;
    setLoadingSearch(true);
    setHasSearched(false);
    setAltResponse(null);
    setError("");
    setFeedback("");
    try {
      const { data } = await searchParts(trimmedPart, manufacturer, category);
      if (requestId !== searchRequestIdRef.current) return;
      setSearchedPart(trimmedPart);
      setSearch(data);
      const alternatives = new Map();
      for (const row of data.results.filter(item => item.evidence)) {
        const partNumber = row.evidence.alternativePartNumber;
        if (!alternatives.has(partNumber)) {
          alternatives.set(partNumber, { ...row.evidence, partNumber,
            approvalRequired: row.approvalRequired, availableInventory: [] });
        }
        alternatives.get(partNumber).availableInventory.push(row);
      }
      if (alternatives.size) setAltResponse({
        requestedPart: data.results.find(item => item.evidence).evidence.requestedPartNumber,
        alternatives: [...alternatives.values()],
      });
      setHasSearched(true);
    } catch (err) {
      if (requestId !== searchRequestIdRef.current) return;
      setError(err?.message || "Failed to search inventory.");
    } finally {
      if (requestId === searchRequestIdRef.current) {
        setLoadingSearch(false);
      }
    }
  }

  async function handleLoadSosAlternatives(targetId = sosIdInput) {
    if (!targetId) return;
    setLoadingSosAlts(true);
    setError("");
    setFeedback("");
    try {
      const res = await getSosAlternatives(targetId);
      setSosAlts(res.data);
    } catch (err) {
      setSosAlts(null);
      setError(err?.message || "Failed to load SOS alternatives.");
    } finally {
      setLoadingSosAlts(false);
    }
  }

  async function handleDecide(matchId, decision, notes) {
    if (!sosAlts) return;
    setSubmittingDecision(true);
    setError("");
    setFeedback("");
    try {
      const res = await submitTechnicianDecision(sosAlts.sosId, matchId, {
        decision,
        notes,
      });
      const decisionLabel =
        res.data.technicianDecision === "APPROVE"
          ? "Technician-Approved Potential Alternative"
          : "Technician Rejected";
      setFeedback(
        `${decisionLabel} recorded for ${res.data.matchedPartNumber} (${res.data.sellerName}) on SOS #${sosAlts.sosId}.`
      );
      await handleLoadSosAlternatives(sosAlts.sosId);
      if (onRefreshSos && activeRequest?.id === sosAlts.sosId) {
        await onRefreshSos(sosAlts.sosId, { silent: true });
      }
    } catch (err) {
      setError(err?.message || "Failed to submit technician decision.");
    } finally {
      setSubmittingDecision(false);
    }
  }

  return (
    <div className="stack">
      <ErrorMessage message={error} onDismiss={() => setError("")} />

      {feedback && (
        <div className="alert alert-success" role="status">
          <span>{feedback}</span>
        </div>
      )}

      <InventorySearch
        initialQuery={searchedPart}
        search={search}
        hasSearched={hasSearched}
        loading={loadingSearch}
        onSearch={handlePartSearch}
        onRaiseSosForPart={role === "buyer" ? (part) => onNavigate("new-sos", { prefillPart: part }) : undefined}
      />

      {hasSearched && altResponse && (
        <AlternativeComparison
          requestedPart={altResponse.requestedPart}
          alternatives={altResponse.alternatives || []}
        />
      )}

      {role === "technician" && <section className="card stack">
        <div className="row-between">
          <div>
            <h2 className="card-title">SOS Alternative Review &amp; Technician Decision</h2>
            <p className="card-subtitle">
              {IS_JUDGE_MODE ? (
                "Load an existing SOS request to inspect proposed alternative matches and record technician approval or rejection."
              ) : (
                <>
                  Load an existing SOS request to inspect proposed alternative matches (<code className="mono">GET /sos/&#123;id&#125;/alternatives</code>) and approve or reject them.
                </>
              )}
            </p>
          </div>
          {activeRequest && (
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setSosIdInput(String(activeRequest.id));
                handleLoadSosAlternatives(activeRequest.id);
              }}
            >
              Use Active SOS #{activeRequest.id}
            </Button>
          )}
        </div>

        <form
          className="row"
          onSubmit={(e) => {
            e.preventDefault();
            handleLoadSosAlternatives(sosIdInput);
          }}
        >
          <label className="sr-only" htmlFor="sos-alt-lookup-id">
            SOS Request ID
          </label>
          <input
            id="sos-alt-lookup-id"
            type="number"
            min="1"
            className="input tabular"
            style={{ maxWidth: "200px" }}
            placeholder="SOS ID (e.g. 1)"
            value={sosIdInput}
            onChange={(e) => setSosIdInput(e.target.value)}
          />
          <Button
            type="submit"
            variant="primary"
            size="sm"
            loading={loadingSosAlts}
            disabled={!sosIdInput}
          >
            <RefreshIcon size={15} />
            Load SOS Alternatives
          </Button>
        </form>

        {loadingSosAlts && <LoadingSpinner label="Fetching SOS alternative matches..." />}

        {sosAlts && sosAlts.matches.length === 0 && (
          <div className="alert alert-info">
            <span>
              SOS #{sosAlts.sosId} ({sosAlts.requestedPart}) has no alternative matches requiring review.
            </span>
          </div>
        )}
      </section>}

      {sosAlts && sosAlts.matches.length > 0 && (
        <AlternativeComparison
          requestedPart={sosAlts.requestedPart}
          sosMatches={sosAlts.matches}
          sosClosed={sosAlts.accepted != null}
          submitting={submittingDecision}
          onDecideMatch={handleDecide}
        />
      )}
    </div>
  );
}
