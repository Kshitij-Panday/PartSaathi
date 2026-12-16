import Button from "../components/common/Button.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import {
  ActivityIcon,
  CheckCircleIcon,
  PackageIcon,
  SosBoltIcon,
  StoreIcon,
  TerminalIcon,
} from "../components/common/Icons.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import { IS_JUDGE_MODE } from "../config/appMode.js";
import { indexAlternativesBySeller, resolveOfferRouteDisplay } from "../utils/routeLabel.js";

export default function Dashboard({
  activeRequest,
  activeAlternatives,
  sessionRequests,
  onNavigate,
  onSelectSessionRequest,
}) {
  const acceptedOffer =
    activeRequest?.accepted != null
      ? activeRequest.offers.find((o) => o.seller === activeRequest.accepted)
      : null;

  const altBySeller = indexAlternativesBySeller(activeAlternatives);
  const acceptedRoute = acceptedOffer
    ? resolveOfferRouteDisplay(acceptedOffer, altBySeller[acceptedOffer.seller])
    : null;

  const yesOffersCount = activeRequest
    ? activeRequest.offers.filter((o) => o.reply?.yes).length
    : 0;

  return (
    <div className="stack">
      <section className="hero-banner">
        <div>
          <div className="hero-kicker">PartSaathi · Industrial Emergency Procurement</div>
          <h2 className="hero-title">Resolve Factory Line-Down Parts Fast</h2>
          <p className="hero-desc">
            Broadcast urgent spare-part requirements across nearby factories, dealers, and repair shops in timed waves — covering exact parts, verified equivalents, technician-reviewed potential alternatives, and repair routes.
          </p>
        </div>
        <Button variant="sos" size="lg" onClick={() => onNavigate("new-sos")}>
          <SosBoltIcon size={18} />
          Raise Emergency SOS
        </Button>
      </section>

      {activeRequest ? (
        <section className="card stack" aria-label="Current SOS Summary">
          <div className="row-between">
            <div className="row">
              <h3 className="card-title tabular">
                Current SOS Request #{activeRequest.id}
              </h3>
              <StatusBadge variant={activeRequest.accepted != null ? "accepted" : "active"}>
                {activeRequest.accepted != null ? "Accepted" : "Active — Searching"}
              </StatusBadge>
              {!IS_JUDGE_MODE && <StatusBadge variant="neutral">Session State</StatusBadge>}
            </div>
            <Button variant="primary" size="sm" onClick={() => onNavigate("active")}>
              <ActivityIcon size={15} />
              Open Active Workspace
            </Button>
          </div>

          <div className="grid-4">
            <div className="stat-card">
              <span className="stat-label">Part Number</span>
              <span className="stat-value mono" style={{ fontSize: "18px" }}>
                {activeRequest.part}
              </span>
              <span className="stat-note">Elapsed {activeRequest.seconds}s</span>
            </div>

            <div className="stat-card">
              <span className="stat-label">Offers Pinged</span>
              <span className="stat-value tabular" style={{ fontSize: "18px" }}>
                {activeRequest.offers.length}
              </span>
              <span className="stat-note">{yesOffersCount} positive quote(s) received</span>
            </div>

            <div className="stat-card">
              <span className="stat-label">Platform Fee</span>
              <span className="stat-value tabular" style={{ fontSize: "18px" }}>
                {activeRequest.fee_percent}%
              </span>
              <span className="stat-note">Credibility-adjusted buyer tier</span>
            </div>

            <div className="stat-card">
              <span className="stat-label">Accepted Supplier</span>
              <span className="stat-value" style={{ fontSize: "17px" }}>
                {acceptedOffer ? acceptedOffer.name : "Pending"}
              </span>
              <span className="stat-note">
                {acceptedOffer
                  ? `${acceptedRoute.label} · ${acceptedOffer.km} km · ₹${acceptedOffer.reply?.price ?? "—"}`
                  : "Awaiting buyer acceptance"}
              </span>
            </div>
          </div>

          {acceptedOffer && (
            <div className="alert alert-success">
              <div className="row" style={{ gap: "8px" }}>
                <CheckCircleIcon size={17} />
                <span>
                  Confirmed with <strong>{acceptedOffer.name}</strong> ({acceptedRoute.label},{" "}
                  {acceptedOffer.km} km, credibility {acceptedOffer.credibility}) at{" "}
                  <strong>₹{acceptedOffer.reply?.price ?? "—"}</strong>.
                </span>
              </div>
            </div>
          )}
        </section>
      ) : (
        <EmptyState
          icon={<SosBoltIcon size={22} />}
          title="No Active SOS Request Selected"
          description="Raise an emergency SOS when a machine or production line stops, or load an existing request ID in the Active SOS Workspace."
          action={
            <div className="row">
              <Button variant="sos" onClick={() => onNavigate("new-sos")}>
                <SosBoltIcon size={16} />
                Raise Emergency SOS
              </Button>
              <Button variant="secondary" onClick={() => onNavigate("active")}>
                Load Existing Request ID
              </Button>
            </div>
          }
        />
      )}

      <div className="grid-3">
        <div className="card stack">
          <div className="row">
            <ActivityIcon size={18} />
            <h3 className="card-title">Active SOS Workspace</h3>
          </div>
          <p className="card-subtitle">
            Monitor live supplier waves, route matches, credibility scores, technician alternative reviews, and accept incoming quotes.
          </p>
          <div>
            <Button variant="secondary" size="sm" onClick={() => onNavigate("active")}>
              Go to Workspace
            </Button>
          </div>
        </div>

        <div className="card stack">
          <div className="row">
            <PackageIcon size={18} />
            <h3 className="card-title">Supplier Inventory Workspace</h3>
          </div>
          <p className="card-subtitle">
            Manage supplier spare-part inventory, technical specifications, stock availability, and search alternative components.
          </p>
          <div className="row">
            <Button variant="secondary" size="sm" onClick={() => onNavigate("inventory")}>
              Manage Inventory
            </Button>
            <Button variant="ghost" size="sm" onClick={() => onNavigate("inventory-search")}>
              Part Search
            </Button>
          </div>
        </div>

        {IS_JUDGE_MODE ? (
          <div className="card stack">
            <div className="row">
              <StoreIcon size={18} />
              <h3 className="card-title">Supplier Response Workspace</h3>
            </div>
            <p className="card-subtitle">
              Respond to active SOS requests with spare-part availability and pricing quotes across matched suppliers.
            </p>
            <div>
              <Button variant="secondary" size="sm" onClick={() => onNavigate("seller-console")}>
                Open Response Workspace
              </Button>
            </div>
          </div>
        ) : (
          <div className="card stack">
            <div className="row">
              <TerminalIcon size={18} />
              <h3 className="card-title">API Testing</h3>
            </div>
            <p className="card-subtitle">
              Inspect raw HTTP statuses and JSON payloads for the core Spring Boot SOS endpoints.
            </p>
            <div>
              <Button variant="secondary" size="sm" onClick={() => onNavigate("api-testing")}>
                Open API Console
              </Button>
            </div>
          </div>
        )}
      </div>

      <div className="grid-2">
        <section className="card stack">
          <h3 className="card-title">How PartSaathi Works</h3>
          <ol
            style={{
              margin: 0,
              paddingLeft: "18px",
              display: "flex",
              flexDirection: "column",
              gap: "8px",
              color: "var(--text-secondary)",
              fontSize: "13px",
            }}
          >
            <li>
              <strong>Raise SOS:</strong> Submit a part description or code. PartSaathi identifies the requested component
              {IS_JUDGE_MODE ? "." : <> via <code className="mono">POST /sos</code>.</>}
            </li>
            <li>
              <strong>Rescue Routes in Waves:</strong> Wave 1 prioritizes the highest-ranked exact inventory, verified equivalent, and repair-shop candidates (3 suppliers per 30s wave).
            </li>
            <li>
              <strong>Technical Alternative Review:</strong> Potential functional alternatives display specification differences and are held until a technician approves them for that SOS request.
            </li>
            <li>
              <strong>Quotes &amp; Atomic Reservation:</strong> Suppliers confirm availability and pricing; accepting an offer reserves inventory, reveals supplier identity, and updates reliability scores.
            </li>
          </ol>
        </section>

        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title">
              {IS_JUDGE_MODE ? "Evaluation Environment & Recent Requests" : "Session vs. Backend Scope"}
            </h3>
            {!IS_JUDGE_MODE && <StatusBadge variant="neutral">PostgreSQL / JPA</StatusBadge>}
          </div>
          <p style={{ fontSize: "13px", color: "var(--text-secondary)" }}>
            {IS_JUDGE_MODE
              ? "This evaluation environment uses sample supplier data and simulated supplier interactions. Live supplier onboarding and logistics integrations are not connected."
              : `Requests listed below reflect SOS requests opened or created during this browser session (${sessionRequests.length} tracked).`}
          </p>
          {sessionRequests.length > 0 && (
            <div className="row">
              {sessionRequests.map((req) => (
                <Button
                  key={req.id}
                  variant="secondary"
                  size="sm"
                  onClick={() => onSelectSessionRequest(req.id)}
                >
                  #{req.id} · {req.part} {req.accepted != null ? "(Accepted)" : "(Active)"}
                </Button>
              ))}
            </div>
          )}
          {!IS_JUDGE_MODE && (
            <p style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              Developer mode active: API Testing console and backend diagnostic details are visible. Set <code className="mono">VITE_APP_MODE=judge</code> for presentation mode.
            </p>
          )}
        </section>
      </div>
    </div>
  );
}
