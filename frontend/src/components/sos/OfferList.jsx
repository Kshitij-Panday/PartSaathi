import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { StoreIcon } from "../common/Icons.jsx";
import OfferCard from "./OfferCard.jsx";

export default function OfferList({
  request,
  submitting,
  onRequestAccept,
  onOpenSellerConsole,
}) {
  const offers = request.offers || [];
  const hasWaitingOffers = request.accepted == null && offers.some((o) => !o.reply);

  return (
    <section className="stack" aria-label="Matched Seller Offers">
      <div className="row-between">
        <div>
          <h3 style={{ fontSize: "16px", fontWeight: 700 }}>
            Matched Sellers &amp; Offers ({offers.length})
          </h3>
          <p style={{ fontSize: "13px", color: "var(--text-muted)" }}>
            Color-coded by rescue route: exact part, approved equivalent, or nearby repair shop.
          </p>
        </div>

        {hasWaitingOffers && onOpenSellerConsole && (
          <Button variant="secondary" size="sm" onClick={onOpenSellerConsole}>
            <StoreIcon size={15} />
            Respond in Demo Seller Console
          </Button>
        )}
      </div>

      {offers.length === 0 ? (
        <EmptyState
          icon={<StoreIcon size={20} />}
          title="No sellers matched yet"
          description="No sellers were returned in the current wave for this request."
        />
      ) : (
        <div className="grid-2">
          {offers.map((offer) => (
            <OfferCard
              key={offer.seller}
              offer={offer}
              requestAccepted={request.accepted}
              submitting={submitting}
              onRequestAccept={onRequestAccept}
            />
          ))}
        </div>
      )}
    </section>
  );
}
