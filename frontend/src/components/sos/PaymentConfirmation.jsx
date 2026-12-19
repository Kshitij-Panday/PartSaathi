import Button from "../common/Button.jsx";
import { CheckCircleIcon, PackageIcon, StoreIcon } from "../common/Icons.jsx";
import "./payment.css";

const rupees = new Intl.NumberFormat("en-IN", {
  style: "currency", currency: "INR", maximumFractionDigits: 20,
});

export default function PaymentConfirmation({ request, offer, onContinue }) {
  const { number, description, manufacturer, category } = offer.reservedPart;
  const kind = category && category !== "OTHER" ? category.toLowerCase() : "spare part";
  const name = description?.trim() || [manufacturer, kind].filter(Boolean).join(" ");
  return (
    <section className="payment-review card stack" aria-labelledby="payment-heading">
      <div className="row-between">
        <span className="row"><CheckCircleIcon /> Offer accepted</span>
        <strong className="mono">SOS #{request.id}</strong>
      </div>
      <h2 id="payment-heading">Payment confirmation</h2>
      <p className="payment-mode">Demo mode — no payment collected</p>
      <dl>
        <div>
          <dt><PackageIcon /> Accepted part</dt>
          <dd>{name}</dd>
          <dd className="mono">{number}</dd>
          {number !== request.part && <dd className="card-subtitle">Requested part: {request.part}</dd>}
        </div>
        <div>
          <dt><StoreIcon /> Supplier</dt>
          <dd>{offer.name}</dd>
        </div>
        <div>
          <dt>Accepted quote</dt>
          <dd className="tabular payment-amount">{rupees.format(offer.reply.price)}</dd>
        </div>
      </dl>
      <p className="field-hint">One unit is reserved. The delivery simulation started when you accepted the offer.</p>
      <Button onClick={onContinue}>Confirm and Continue to Delivery</Button>
    </section>
  );
}
