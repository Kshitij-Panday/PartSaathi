import Button from "../common/Button.jsx";
import { CheckCircleIcon, MapPinIcon, ShieldIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";

const ROUTE_META = {
  exact: { label: "Exact Part Match", badge: "exact", cardClass: "route-exact" },
  equivalent: { label: "Equivalent Part", badge: "equivalent", cardClass: "route-equivalent" },
  repair: { label: "Repair Shop", badge: "repair", cardClass: "route-repair" },
};

export default function OfferCard({ offer, requestAccepted, submitting, onRequestAccept }) {
  const isThisAccepted = requestAccepted === offer.seller;
  const isClosed = requestAccepted != null;
  const routeInfo = ROUTE_META[offer.route] || {
    label: offer.route,
    badge: "neutral",
    cardClass: "",
  };

  let replyBadge = <StatusBadge variant="neutral">Waiting for reply</StatusBadge>;
  if (offer.reply) {
    replyBadge = offer.reply.yes ? (
      <StatusBadge variant="yes">Available — Quoted</StatusBadge>
    ) : (
      <StatusBadge variant="no">Declined (No)</StatusBadge>
    );
  }

  return (
    <article
      className={`offer-card ${routeInfo.cardClass} ${isThisAccepted ? "accepted" : ""}`}
    >
      <div className="offer-top">
        <div>
          <div className="row" style={{ gap: "8px" }}>
            <h4 className="offer-name">{offer.name}</h4>
            {isThisAccepted && (
              <StatusBadge variant="accepted">
                <CheckCircleIcon size={12} />
                Accepted
              </StatusBadge>
            )}
          </div>
          <div style={{ marginTop: "6px" }}>
            <StatusBadge variant={routeInfo.badge}>{routeInfo.label}</StatusBadge>
          </div>
        </div>
        {replyBadge}
      </div>

      <div className="offer-meta">
        <span className="offer-meta-item tabular">
          <MapPinIcon size={14} />
          {offer.km} km away
        </span>
        <span className="offer-meta-item tabular">
          <ShieldIcon size={14} />
          Credibility: <strong>{offer.credibility}</strong>
        </span>
        <span className="offer-meta-item tabular" style={{ color: "var(--text-muted)" }}>
          Seller ID #{offer.seller}
        </span>
      </div>

      <div className="offer-footer">
        <div>
          <span style={{ fontSize: "12px", color: "var(--text-muted)", display: "block" }}>
            Offered Price
          </span>
          <span className="offer-price tabular">
            {offer.reply?.yes ? `₹${offer.reply.price}` : "—"}
          </span>
        </div>

        {!isClosed && offer.reply?.yes && (
          <Button
            variant="success"
            size="sm"
            disabled={submitting}
            onClick={() => onRequestAccept(offer)}
          >
            Accept Offer
          </Button>
        )}

        {!isClosed && !offer.reply && (
          <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
            Awaiting response
          </span>
        )}
      </div>
    </article>
  );
}
