import Button from "../components/common/Button.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import {
  ActivityIcon,
  CheckCircleIcon,
  SosBoltIcon,
  StoreIcon,
  TerminalIcon,
} from "../components/common/Icons.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";

export default function Dashboard({
  activeRequest,
  sessionRequests,
  onNavigate,
  onSelectSessionRequest,
}) {
  const acceptedOffer =
    activeRequest?.accepted != null
      ? activeRequest.offers.find((o) => o.seller === activeRequest.accepted)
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
            Broadcast urgent spare-part requirements across nearby factories, dealers, and repair shops in timed waves — covering exact parts, approved equivalents, and repair routes.
          </p>
        </div>
        <Button variant="sos" size="lg" onClick={() => onNavigate("new-sos")}>
          <SosBoltIcon size={18} />
          Raise Emergency SOS
        </Button>
      </section>

      {activeRequest ? (
        <section className="card stack" aria-label="Current Session SOS Summary">
          <div className="row-between">
            <div className="row">
              <h3 className="card-title tabular">
                Current SOS Request #{activeRequest.id}
              </h3>
              <StatusBadge variant={activeRequest.accepted != null ? "accepted" : "active"}>
                {activeRequest.accepted != null ? "Accepted" : "Active — Searching"}
              </StatusBadge>
              <StatusBadge variant="neutral">Session State</StatusBadge>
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
              <span className="stat-label">Accepted Seller</span>
              <span className="stat-value" style={{ fontSize: "17px" }}>
                {acceptedOffer ? acceptedOffer.name : "Pending"}
              </span>
              <span className="stat-note">
                {acceptedOffer
                  ? `${acceptedOffer.route} · ${acceptedOffer.km} km · ₹${acceptedOffer.reply?.price ?? "—"}`
                  : "Awaiting buyer acceptance"}
              </span>
            </div>
          </div>

          {acceptedOffer && (
            <div className="alert alert-success">
              <div className="row" style={{ gap: "8px" }}>
                <CheckCircleIcon size={17} />
                <span>
                  Confirmed with <strong>{acceptedOffer.name}</strong> ({acceptedOffer.route},{" "}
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
          title="No Active SOS Request in This Session"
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
            Monitor live seller waves, route matches (exact, equivalent, repair), credibility scores, and accept incoming quotes.
          </p>
          <div>
            <Button variant="secondary" size="sm" onClick={() => onNavigate("active")}>
              Go to Workspace
            </Button>
          </div>
        </div>

        <div className="card stack">
          <div className="row">
            <StoreIcon size={18} />
            <h3 className="card-title">Demo Seller Console</h3>
          </div>
          <p className="card-subtitle">
            Simulate seller Yes/No responses and prices against any open SOS request ID while chat channels are offline.
          </p>
          <div>
            <Button variant="secondary" size="sm" onClick={() => onNavigate("seller-console")}>
              Open Demo Console
            </Button>
          </div>
        </div>

        <div className="card stack">
          <div className="row">
            <TerminalIcon size={18} />
            <h3 className="card-title">API Testing</h3>
          </div>
          <p className="card-subtitle">
            Inspect raw HTTP statuses and JSON payloads for all four active Spring Boot endpoints.
          </p>
          <div>
            <Button variant="secondary" size="sm" onClick={() => onNavigate("api-testing")}>
              Open API Console
            </Button>
          </div>
        </div>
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
              <strong>Raise SOS:</strong> Submit a part description or code. PartSaathi extracts the part identifier via <code className="mono">POST /sos</code>.
            </li>
            <li>
              <strong>Three Rescue Routes in Waves:</strong> Wave 1 selects the highest-ranked exact, equivalent, and repair-shop candidates (3 sellers per 30s wave).
            </li>
            <li>
              <strong>Seller Quotes:</strong> Sellers confirm availability with a quote price (or an honest No) via <code className="mono">POST /sos/&#123;id&#125;/reply</code>.
            </li>
            <li>
              <strong>Accept &amp; Update Credibility:</strong> Accepting an offer via <code className="mono">POST /sos/&#123;id&#125;/accept/&#123;seller&#125;</code> reveals the seller&rsquo;s identity and updates reliability scores.
            </li>
          </ol>
        </section>

        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title">Session vs. Backend Scope</h3>
            <StatusBadge variant="neutral">In-Memory Backend</StatusBadge>
          </div>
          <p style={{ fontSize: "13px", color: "var(--text-secondary)" }}>
            The backend currently stores SOS requests and sample sellers in memory and exposes the 4 core SOS workflow endpoints. Requests listed below reflect only your current browser session ({sessionRequests.length} tracked).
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
          <p style={{ fontSize: "12px", color: "var(--text-muted)" }}>
            Not yet implemented on backend: historical request listing API, PostgreSQL persistence, seller authentication, delivery rider/OTP tracking, and WhatsApp/Gemini integration.
          </p>
        </section>
      </div>
    </div>
  );
}
