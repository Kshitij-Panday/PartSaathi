import { useEffect, useState } from "react";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import { resolveOfferRouteDisplay } from "../../utils/routeLabel.js";
import Button from "../common/Button.jsx";
import StatusBadge from "../common/StatusBadge.jsx";

export default function SellerReplyCard({
  requestId,
  offers,
  altBySeller = {},
  requestClosed,
  submitting,
  onSubmitReply,
}) {
  const [selectedSeller, setSelectedSeller] = useState("");
  const [yes, setYes] = useState(true);
  const [price, setPrice] = useState("450");
  const [localError, setLocalError] = useState("");

  useEffect(() => {
    if (!offers || offers.length === 0) {
      setSelectedSeller("");
      return;
    }
    const stillValid = offers.some((o) => String(o.seller) === String(selectedSeller));
    if (!stillValid) {
      const firstOpen = offers.find((o) => !o.reply) || offers[0];
      setSelectedSeller(String(firstOpen.seller));
    }
  }, [offers, selectedSeller]);

  const currentOffer = offers.find((o) => String(o.seller) === String(selectedSeller));

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting || requestClosed) return;

    if (!selectedSeller) {
      setLocalError("Select a matched supplier from the loaded SOS request.");
      return;
    }
    if (yes && (!price || Number(price) <= 0 || !Number.isFinite(Number(price)))) {
      setLocalError("Enter a valid positive price in ₹ when replying Yes.");
      return;
    }

    setLocalError("");
    await onSubmitReply(requestId, {
      seller: Number(selectedSeller),
      yes,
      price: yes ? Number(price) : 0,
    });
  }

  return (
    <form className="card stack" onSubmit={handleSubmit}>
      <div className="row-between">
        <div>
          <h3 className="card-title">Submit Supplier Response</h3>
          {!IS_JUDGE_MODE && (
            <p className="card-subtitle">
              Posts directly to <code className="mono">POST /sos/{requestId}/reply</code>
            </p>
          )}
        </div>
        {requestClosed && <StatusBadge variant="accepted">Request Closed (Accepted)</StatusBadge>}
      </div>

      {localError && (
        <div className="alert alert-error" role="alert">
          <span>{localError}</span>
        </div>
      )}

      <div className="grid-2">
        <div className="field">
          <label className="field-label" htmlFor="console-seller-select">
            {IS_JUDGE_MODE ? "Matched Supplier" : `Pinged Supplier (SOS #${requestId})`}
          </label>
          <select
            id="console-seller-select"
            className="select"
            value={selectedSeller}
            onChange={(e) => setSelectedSeller(e.target.value)}
            disabled={submitting || requestClosed || offers.length === 0}
          >
            {offers.map((offer) => {
              const routeInfo = resolveOfferRouteDisplay(offer, altBySeller[offer.seller]);
              return (
                <option key={offer.seller} value={offer.seller}>
                  {offer.name} (ID #{offer.seller} · {routeInfo.label} · {offer.km} km)
                </option>
              );
            })}
          </select>
          {currentOffer && (
            <span className="field-hint">
              Current reply:{" "}
              {!currentOffer.reply
                ? "waiting"
                : currentOffer.reply.yes
                  ? `Yes (₹${currentOffer.reply.price})`
                  : "No"}
            </span>
          )}
        </div>

        <div className="field">
          <span className="field-label">Availability Decision</span>
          <div className="row">
            <Button
              type="button"
              variant={yes ? "success" : "secondary"}
              size="md"
              disabled={submitting || requestClosed}
              onClick={() => setYes(true)}
            >
              Yes (Can Supply)
            </Button>
            <Button
              type="button"
              variant={!yes ? "danger" : "secondary"}
              size="md"
              disabled={submitting || requestClosed}
              onClick={() => setYes(false)}
            >
              No (Unavailable)
            </Button>
          </div>
        </div>
      </div>

      {yes && (
        <div className="field" style={{ maxWidth: "280px" }}>
          <label className="field-label" htmlFor="console-price-input">
            Quoted Price (₹)
          </label>
          <input
            id="console-price-input"
            type="number"
            min="1"
            step="any"
            className="input tabular"
            value={price}
            onChange={(e) => setPrice(e.target.value)}
            disabled={submitting || requestClosed}
          />
        </div>
      )}

      <div className="row-between">
        <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
          Honest &ldquo;No&rdquo; replies preserve reliability without penalty.
        </span>
        <Button
          type="submit"
          variant={yes ? "primary" : "danger"}
          loading={submitting}
          disabled={requestClosed || offers.length === 0}
        >
          {submitting ? "Submitting..." : yes ? "Send Yes Quote" : "Send No Reply"}
        </Button>
      </div>
    </form>
  );
}
