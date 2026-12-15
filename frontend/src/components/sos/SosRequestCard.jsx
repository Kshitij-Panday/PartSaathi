import { CheckCircleIcon, ClockIcon, ShieldIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";

const WAVE_SECONDS = 30;

export default function SosRequestCard({ request }) {
  const isAccepted = request.accepted != null;
  const currentWave = Math.floor(request.seconds / WAVE_SECONDS) + 1;
  const secondsToNextWave = WAVE_SECONDS - (request.seconds % WAVE_SECONDS);
  const acceptedOffer = isAccepted
    ? request.offers.find((offer) => offer.seller === request.accepted)
    : null;

  return (
    <section className="card stack" aria-label="SOS Request Summary">
      <div className="row-between">
        <div className="row">
          <h2 className="card-title tabular" style={{ fontSize: "19px" }}>
            SOS Request #{request.id}
          </h2>
          <StatusBadge variant={isAccepted ? "accepted" : "active"}>
            {isAccepted ? "Accepted" : "Active — Searching Sellers"}
          </StatusBadge>
        </div>

        <div className="row" style={{ fontSize: "13px", color: "var(--text-secondary)" }}>
          <ClockIcon size={15} />
          <span className="tabular">
            Elapsed: <strong>{request.seconds}s</strong>
          </span>
        </div>
      </div>

      <div className="grid-4">
        <div className="stat-card">
          <span className="stat-label">Identified Part</span>
          <span className="stat-value mono" style={{ fontSize: "18px" }}>
            {request.part}
          </span>
          <span className="stat-note">Extracted by backend parser</span>
        </div>

        <div className="stat-card">
          <span className="stat-label">Seller Wave</span>
          <span className="stat-value tabular" style={{ fontSize: "18px" }}>
            {isAccepted ? `Closed (Wave ${currentWave})` : `Wave ${currentWave}`}
          </span>
          <span className="stat-note tabular">
            {isAccepted
              ? "Polling stopped after acceptance"
              : `Next wave in ${secondsToNextWave}s (${WAVE_SECONDS}s window)`}
          </span>
        </div>

        <div className="stat-card">
          <span className="stat-label">Platform Fee</span>
          <span className="stat-value tabular" style={{ fontSize: "18px" }}>
            {request.fee_percent}%
          </span>
          <span className="stat-note">Based on buyer credibility tier</span>
        </div>

        <div className="stat-card">
          <span className="stat-label">Sellers Pinged</span>
          <span className="stat-value tabular" style={{ fontSize: "18px" }}>
            {request.offers.length}
          </span>
          <span className="stat-note">
            {request.offers.filter((o) => o.reply?.yes).length} positive offer(s)
          </span>
        </div>
      </div>

      {isAccepted && acceptedOffer && (
        <div className="alert alert-success">
          <div className="row" style={{ gap: "10px" }}>
            <CheckCircleIcon size={18} />
            <div>
              <strong>Offer Accepted from {acceptedOffer.name}</strong>
              <div style={{ marginTop: "2px" }}>
                Route: <strong>{acceptedOffer.route}</strong> · Distance:{" "}
                <strong>{acceptedOffer.km} km</strong> · Updated credibility:{" "}
                <strong className="tabular">{acceptedOffer.credibility}</strong> · Quoted price:{" "}
                <strong className="tabular">
                  {acceptedOffer.reply ? `₹${acceptedOffer.reply.price}` : "—"}
                </strong>
              </div>
            </div>
          </div>
          <StatusBadge variant="accepted">
            <ShieldIcon size={13} />
            Fee {request.fee_percent}%
          </StatusBadge>
        </div>
      )}
    </section>
  );
}
