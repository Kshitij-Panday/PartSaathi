import { useEffect, useState } from "react";
import { getSosAlternatives } from "../../services/inventoryApi.js";
import { indexAlternativesBySeller, resolveOfferRouteDisplay } from "../../utils/routeLabel.js";
import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import ErrorMessage from "../common/ErrorMessage.jsx";
import { RefreshIcon, StoreIcon } from "../common/Icons.jsx";
import LoadingSpinner from "../common/LoadingSpinner.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import { useAccount } from "../../auth/Account.jsx";
import DeliveryTracking from "../delivery/DeliveryTracking.jsx";
import SellerReplyCard from "./SellerReplyCard.jsx";

export default function SellerConsole({
  activeRequest,
  activeAlternatives,
  sessionRequests,
  loading,
  submitting,
  error,
  onClearError,
  onLoadRequest,
  onSubmitReply,
}) {
  const { sellerId } = useAccount();
  const [requestIdInput, setRequestIdInput] = useState(
    activeRequest?.id ? String(activeRequest.id) : ""
  );
  const [loadedRequest, setLoadedRequest] = useState(activeRequest || null);
  const [loadedAlternatives, setLoadedAlternatives] = useState(activeAlternatives || null);
  const [feedback, setFeedback] = useState("");

  useEffect(() => {
    if (activeRequest && (!loadedRequest || loadedRequest.id === activeRequest.id)) {
      setLoadedRequest(activeRequest);
      setRequestIdInput(String(activeRequest.id));
      if (activeAlternatives && activeAlternatives.sosId === activeRequest.id) {
        setLoadedAlternatives(activeAlternatives);
      }
    }
  }, [activeRequest, activeAlternatives, loadedRequest]);

  async function handleLoad(idToLoad) {
    setFeedback("");
    if (onClearError) onClearError();
    try {
      const sos = await onLoadRequest(idToLoad);
      setLoadedRequest(sos);
      setRequestIdInput(String(sos.id));
      try {
        const altRes = await getSosAlternatives(sos.id);
        setLoadedAlternatives(altRes.data);
      } catch {
        setLoadedAlternatives(null);
      }
    } catch {
      // Error surfaced via ErrorMessage.
    }
  }

  async function handleReply(id, payload) {
    setFeedback("");
    try {
      const updated = await onSubmitReply(id, payload);
      setLoadedRequest(updated);
      setFeedback(
        `Reply recorded for SOS #${updated.id}: Supplier #${payload.seller} replied ${
          payload.yes ? `Yes (₹${payload.price})` : "No"
        }.`
      );
    } catch {
      // Error surfaced via ErrorMessage.
    }
  }

  const altBySeller = indexAlternativesBySeller(loadedAlternatives);

  return (
    <div className="stack">
      <section className="card stack">
        <div className="row-between">
          <div>
            <h2 className="card-title">Load SOS Request</h2>
            <p className="card-subtitle">
              Choose a request from your supplier inbox or enter its number here.
            </p>
          </div>
          {sessionRequests.length > 0 && (
            <div className="row">
              <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>Session IDs:</span>
              {sessionRequests.map((item) => (
                <Button
                  key={item.id}
                  variant={loadedRequest?.id === item.id ? "primary" : "secondary"}
                  size="sm"
                  onClick={() => handleLoad(item.id)}
                >
                  #{item.id} ({item.part})
                </Button>
              ))}
            </div>
          )}
        </div>

        <form
          className="row"
          onSubmit={(e) => {
            e.preventDefault();
            handleLoad(requestIdInput);
          }}
        >
          <label className="sr-only" htmlFor="seller-console-request-id">
            SOS Request ID
          </label>
          <input
            id="seller-console-request-id"
            type="number"
            min="1"
            className="input tabular"
            style={{ maxWidth: "200px" }}
            value={requestIdInput}
            onChange={(e) => setRequestIdInput(e.target.value)}
            placeholder="SOS ID (e.g. 1)"
          />
          <Button type="submit" variant="primary" loading={loading}>
            <RefreshIcon size={15} />
            Load Request
          </Button>
        </form>
      </section>

      <ErrorMessage message={error} onDismiss={onClearError} />

      {feedback && (
        <div className="alert alert-success" role="status">
          <span>{feedback}</span>
        </div>
      )}

      {loading && !loadedRequest ? (
        <div className="card">
          <LoadingSpinner label="Loading SOS request offers..." />
        </div>
      ) : !loadedRequest ? (
        <EmptyState
          icon={<StoreIcon size={20} />}
          title="No SOS request loaded"
          description="Open your supplier inbox to find requests available to you."
        />
      ) : (
        <>
          <section className="card stack">
            <div className="row-between">
              <div className="row">
                <h3 className="card-title tabular">
                  Request #{loadedRequest.id} · <span className="mono">{loadedRequest.part}</span>
                </h3>
                <StatusBadge variant={loadedRequest.accepted != null ? "accepted" : "active"}>
                  {loadedRequest.accepted != null
                    ? `Accepted (Supplier #${loadedRequest.accepted})`
                    : "Open for Replies"}
                </StatusBadge>
              </div>
              <span style={{ fontSize: "13px", color: "var(--text-secondary)" }} className="tabular">
                Elapsed: {loadedRequest.seconds}s · Fee: {loadedRequest.fee_percent}%
              </span>
            </div>

            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Supplier</th>
                    <th>Match Classification</th>
                    <th>Distance</th>
                    <th>Credibility</th>
                    <th>Current Reply</th>
                  </tr>
                </thead>
                <tbody>
                  {loadedRequest.offers.map((offer) => {
                    const routeInfo = resolveOfferRouteDisplay(
                      offer,
                      altBySeller[offer.seller]
                    );
                    return (
                      <tr key={offer.seller}>
                        <td>
                          <strong>{offer.name}</strong>{" "}
                          <span style={{ color: "var(--text-muted)" }}>(#{offer.seller})</span>
                        </td>
                        <td>
                          <StatusBadge variant={routeInfo.badge}>{routeInfo.label}</StatusBadge>
                        </td>
                        <td className="tabular">{offer.km} km</td>
                        <td className="tabular">{offer.credibility}</td>
                        <td>
                          {!offer.reply ? (
                            <StatusBadge variant="neutral">Waiting</StatusBadge>
                          ) : offer.reply.yes ? (
                            <StatusBadge variant="yes">Yes · ₹{offer.reply.price}</StatusBadge>
                          ) : (
                            <StatusBadge variant="no">No</StatusBadge>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </section>

          {loadedRequest.accepted === sellerId && (
            <DeliveryTracking key={loadedRequest.id} orderId={loadedRequest.id} />
          )}
          <SellerReplyCard
            requestId={loadedRequest.id}
            offers={loadedRequest.offers}
            altBySeller={altBySeller}
            requestClosed={loadedRequest.accepted != null}
            submitting={submitting}
            onSubmitReply={handleReply}
          />
        </>
      )}
    </div>
  );
}
