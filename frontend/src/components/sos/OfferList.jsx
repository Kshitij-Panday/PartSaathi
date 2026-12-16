import { indexAlternativesBySeller } from "../../utils/routeLabel.js";
import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { StoreIcon } from "../common/Icons.jsx";
import OfferCard from "./OfferCard.jsx";

export default function OfferList({
  request,
  alternatives,
  submitting,
  onRequestAccept,
  onOpenSellerConsole,
}) {
  const offers = request.offers || [];
  const altBySeller = indexAlternativesBySeller(alternatives);
  const hasWaitingOffers = request.accepted == null && offers.some((o) => !o.reply);

  return (
    <section className="stack" aria-label="Matched Supplier Offers">
      <div className="row-between">
        <div>
          <h3 style={{ fontSize: "16px", fontWeight: 700 }}>
            Matched Suppliers &amp; Offers ({offers.length})
          </h3>
          <p style={{ fontSize: "13px", color: "var(--text-muted)" }}>
            Categorized by match type: exact part match, verified or technician-approved alternative, or repair shop.
          </p>
        </div>

        {hasWaitingOffers && onOpenSellerConsole && (
          <Button variant="secondary" size="sm" onClick={onOpenSellerConsole}>
            <StoreIcon size={15} />
            Open Supplier Response Workspace
          </Button>
        )}
      </div>

      {offers.length === 0 ? (
        <EmptyState
          icon={<StoreIcon size={20} />}
          title="No suppliers dispatched yet"
          description="No confirmed suppliers were matched in the current wave. Review any pending alternative recommendations below."
        />
      ) : (
        <div className="grid-2">
          {offers.map((offer) => (
            <OfferCard
              key={offer.seller}
              offer={offer}
              alternativeMatch={altBySeller[offer.seller]}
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
