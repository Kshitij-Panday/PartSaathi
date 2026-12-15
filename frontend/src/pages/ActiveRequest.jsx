import { useState } from "react";
import Button from "../components/common/Button.jsx";
import ConfirmDialog from "../components/common/ConfirmDialog.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import { ActivityIcon, CheckCircleIcon, CloseIcon, RefreshIcon, SosBoltIcon } from "../components/common/Icons.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import OfferList from "../components/sos/OfferList.jsx";
import RequestTimeline from "../components/sos/RequestTimeline.jsx";
import SosRequestCard from "../components/sos/SosRequestCard.jsx";

export default function ActiveRequest({
  activeRequest,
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

  async function handleLookup(event) {
    event.preventDefault();
    if (!lookupId) return;
    if (onClearError) onClearError();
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

  const isClosed = activeRequest?.accepted != null;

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
          description="Raise a new emergency SOS request or enter an existing request ID above to monitor seller waves and accept quotes."
          action={
            <Button variant="sos" onClick={() => onNavigate("new-sos")}>
              <SosBoltIcon size={16} />
              Raise Emergency SOS
            </Button>
          }
        />
      ) : (
        <>
          <SosRequestCard request={activeRequest} />
          <RequestTimeline request={activeRequest} />
          <OfferList
            request={activeRequest}
            submitting={submitting}
            onRequestAccept={(offer) => setPendingAcceptOffer(offer)}
            onOpenSellerConsole={() => onNavigate("seller-console")}
          />
        </>
      )}

      <ConfirmDialog
        open={Boolean(pendingAcceptOffer)}
        title="Confirm Offer Acceptance"
        description={
          pendingAcceptOffer && activeRequest
            ? `Accept ${pendingAcceptOffer.name} (${pendingAcceptOffer.route}, ${pendingAcceptOffer.km} km) at ₹${pendingAcceptOffer.reply?.price} for SOS #${activeRequest.id}? This closes the SOS request and updates seller & buyer credibility scores.`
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
