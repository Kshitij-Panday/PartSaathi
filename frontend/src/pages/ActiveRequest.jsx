import { useCallback, useEffect, useState } from "react";
import Button from "../components/common/Button.jsx";
import ConfirmDialog from "../components/common/ConfirmDialog.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import { ActivityIcon, CheckCircleIcon, CloseIcon, RefreshIcon, SosBoltIcon } from "../components/common/Icons.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import AlternativeComparison from "../components/inventory/AlternativeComparison.jsx";
import OfferList from "../components/sos/OfferList.jsx";
import RequestTimeline from "../components/sos/RequestTimeline.jsx";
import SosRequestCard from "../components/sos/SosRequestCard.jsx";
import {
  getSosAlternatives,
  submitTechnicianDecision,
} from "../services/inventoryApi.js";
import { indexAlternativesBySeller, resolveOfferRouteDisplay } from "../utils/routeLabel.js";

export default function ActiveRequest({
  activeRequest,
  activeAlternatives,
  loading,
  submitting,
  error,
  autoPolling,
  createdNotice,
  onDismissCreatedNotice,
  onToggleAutoPolling,
  onClearError,
  onRefresh,
  onAcceptOffer,
  onNavigate,
}) {
  const [lookupId, setLookupId] = useState("");
  const [pendingAcceptOffer, setPendingAcceptOffer] = useState(null);
  const [sosAlternatives, setSosAlternatives] = useState(activeAlternatives || null);
  const [decisionSubmitting, setDecisionSubmitting] = useState(false);
  const [decisionFeedback, setDecisionFeedback] = useState("");
  const [decisionError, setDecisionError] = useState("");

  useEffect(() => {
    if (activeAlternatives && activeAlternatives.sosId === activeRequest?.id) {
      setSosAlternatives(activeAlternatives);
    }
  }, [activeAlternatives, activeRequest?.id]);

  const loadAlternatives = useCallback(async (sosId) => {
    if (!sosId) {
      setSosAlternatives(null);
      return;
    }
    try {
      const res = await getSosAlternatives(sosId);
      setSosAlternatives(res.data);
    } catch {
      // Non-blocking fallback
    }
  }, []);

  useEffect(() => {
    loadAlternatives(activeRequest?.id);
  }, [activeRequest?.id, activeRequest?.accepted, loadAlternatives]);

  async function handleLookup(event) {
    event.preventDefault();
    if (!lookupId) return;
    if (onClearError) onClearError();
    setDecisionFeedback("");
    setDecisionError("");
    try {
      await onRefresh(Number(lookupId));
      setLookupId("");
    } catch {
      // Error surfaced via ErrorMessage.
    }
  }

  async function handleConfirmAccept() {
    if (!activeRequest || !pendingAcceptOffer) return;
    try {
      await onAcceptOffer(activeRequest.id, pendingAcceptOffer.seller);
      setPendingAcceptOffer(null);
    } catch {
      // Error surfaced via ErrorMessage.
    }
  }

  async function handleDecideAlternative(matchId, decision, notes) {
    if (!activeRequest) return;
    setDecisionSubmitting(true);
    setDecisionError("");
    setDecisionFeedback("");
    try {
      const res = await submitTechnicianDecision(activeRequest.id, matchId, {
        decision,
        notes,
      });
      const label =
        res.data.technicianDecision === "APPROVE"
          ? "Technician-Approved Potential Alternative"
          : "Technician Rejected";
      setDecisionFeedback(
        `${label} recorded for ${res.data.matchedPartNumber} (${res.data.sellerName}).`
      );
      await loadAlternatives(activeRequest.id);
      await onRefresh(activeRequest.id, { silent: true });
    } catch (err) {
      setDecisionError(err?.message || "Failed to record technician decision.");
    } finally {
      setDecisionSubmitting(false);
    }
  }

  const isClosed = activeRequest?.accepted != null;
  const altBySeller = indexAlternativesBySeller(sosAlternatives);
  const pendingOfferRoute = pendingAcceptOffer
    ? resolveOfferRouteDisplay(pendingAcceptOffer, altBySeller[pendingAcceptOffer.seller])
    : null;

  return (
    <div className="stack">
      {createdNotice && (
        <div className="alert alert-success" role="status">
          <div className="row" style={{ gap: "8px" }}>
            <CheckCircleIcon size={17} />
            <span>
              Created <strong>SOS Request #{createdNotice.id}</strong> · Identified part:{" "}
              <strong className="mono">{createdNotice.part}</strong>
            </span>
          </div>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            style={{ padding: "2px 6px", color: "inherit" }}
            aria-label="Dismiss confirmation"
            onClick={onDismissCreatedNotice}
          >
            <CloseIcon size={14} />
          </button>
        </div>
      )}

      <section className="card row-between">
        <form className="row" onSubmit={handleLookup}>
          <label className="sr-only" htmlFor="active-sos-lookup">
            Load SOS Request by ID
          </label>
          <input
            id="active-sos-lookup"
            type="number"
            min="1"
            className="input tabular"
            style={{ width: "170px" }}
            placeholder="Load SOS ID..."
            value={lookupId}
            onChange={(e) => setLookupId(e.target.value)}
          />
          <Button type="submit" variant="secondary" size="sm" disabled={loading || !lookupId}>
            Load Request
          </Button>
        </form>

        <div className="row">
          {activeRequest && (
            <>
              <StatusBadge variant={isClosed ? "neutral" : autoPolling ? "info" : "neutral"}>
                {isClosed
                  ? "Auto-polling stopped (Accepted)"
                  : autoPolling
                    ? "Auto-polling every 3s"
                    : "Auto-polling paused"}
              </StatusBadge>
              {!isClosed && (
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => onToggleAutoPolling(!autoPolling)}
                >
                  {autoPolling ? "Pause Polling" : "Resume Polling"}
                </Button>
              )}
              <Button
                variant="primary"
                size="sm"
                loading={loading}
                onClick={() => onRefresh(activeRequest.id)}
              >
                <RefreshIcon size={15} />
                Refresh Status
              </Button>
            </>
          )}
        </div>
      </section>

      <ErrorMessage message={error} onDismiss={onClearError} />

      {loading && !activeRequest ? (
        <div className="card">
          <LoadingSpinner label="Fetching SOS request status..." />
        </div>
      ) : !activeRequest ? (
        <EmptyState
          icon={<ActivityIcon size={22} />}
          title="No SOS Request Selected"
          description="Raise a new emergency SOS request or enter an existing request ID above to monitor supplier waves and accept quotes."
          action={
            <Button variant="sos" onClick={() => onNavigate("new-sos")}>
              <SosBoltIcon size={16} />
              Raise Emergency SOS
            </Button>
          }
        />
      ) : (
        <>
          <SosRequestCard request={activeRequest} alternatives={sosAlternatives} />
          <RequestTimeline request={activeRequest} />
          <OfferList
            request={activeRequest}
            alternatives={sosAlternatives}
            submitting={submitting}
            onRequestAccept={(offer) => setPendingAcceptOffer(offer)}
            onOpenSellerConsole={() => onNavigate("seller-console")}
          />

          <ErrorMessage message={decisionError} onDismiss={() => setDecisionError("")} />
          {decisionFeedback && (
            <div className="alert alert-success" role="status">
              <span>{decisionFeedback}</span>
            </div>
          )}
          {sosAlternatives && sosAlternatives.matches.length > 0 && (
            <AlternativeComparison
              requestedPart={sosAlternatives.requestedPart}
              sosMatches={sosAlternatives.matches}
              sosClosed={isClosed}
              submitting={decisionSubmitting}
              onDecideMatch={handleDecideAlternative}
            />
          )}
        </>
      )}

      <ConfirmDialog
        open={Boolean(pendingAcceptOffer)}
        title="Confirm Offer Acceptance"
        description={
          pendingAcceptOffer && activeRequest
            ? `Accept ${pendingAcceptOffer.name} (${pendingOfferRoute?.label}, ${pendingAcceptOffer.km} km) at ₹${pendingAcceptOffer.reply?.price} for SOS #${activeRequest.id}? This closes the SOS request, reserves stock where applicable, and updates reliability scores.`
            : ""
        }
        confirmLabel="Accept Offer"
        variant="success"
        loading={submitting}
        onConfirm={handleConfirmAccept}
        onCancel={() => setPendingAcceptOffer(null)}
      />
    </div>
  );
}
