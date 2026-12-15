import { useState } from "react";
import Button from "../components/common/Button.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import { API_BASE_URL } from "../services/apiClient.js";

export default function ApiTesting({
  activeRequest,
  apiConnected,
  lastOperation,
  submitting,
  loading,
  error,
  onClearError,
  onCreateSos,
  onGetStatus,
  onSubmitReply,
  onAcceptOffer,
}) {
  const [sosText, setSosText] = useState("need bearing 6205-2RS urgently");
  const [buyerId, setBuyerId] = useState("");
  const [requestId, setRequestId] = useState(activeRequest?.id ? String(activeRequest.id) : "1");
  const [sellerId, setSellerId] = useState("1");
  const [replyYes, setReplyYes] = useState(true);
  const [replyPrice, setReplyPrice] = useState("450");

  async function runAction(fn) {
    if (onClearError) onClearError();
    try {
      const sos = await fn();
      if (sos?.id) {
        setRequestId(String(sos.id));
      }
    } catch {
      // Error surfaced via lastOperation & ErrorMessage.
    }
  }

  const busy = submitting || loading;

  return (
    <div className="stack">
      <section className="card row-between">
        <div>
          <h2 className="card-title">Configured Backend Endpoint</h2>
          <p className="card-subtitle">
            Base URL from <code className="mono">VITE_API</code>:{" "}
            <strong className="mono">{API_BASE_URL}</strong>
          </p>
        </div>

        <StatusBadge
          variant={
            apiConnected === true ? "accepted" : apiConnected === false ? "error" : "neutral"
          }
        >
          {apiConnected === true
            ? "Connectivity Confirmed"
            : apiConnected === false
              ? "Connection Failed"
              : "Untested (Run an Endpoint Below)"}
        </StatusBadge>
      </section>

      <ErrorMessage message={error} onDismiss={onClearError} />

      <div className="grid-2">
        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title mono">1. POST /sos</h3>
            <StatusBadge variant="active">Create SOS</StatusBadge>
          </div>
          <div className="field">
            <label className="field-label" htmlFor="api-sos-text">
              text
            </label>
            <input
              id="api-sos-text"
              className="input"
              value={sosText}
              onChange={(e) => setSosText(e.target.value)}
            />
          </div>
          <div className="field">
            <label className="field-label" htmlFor="api-sos-buyer">
              buyer (optional seller ID, defaults to 3 on backend)
            </label>
            <input
              id="api-sos-buyer"
              type="number"
              className="input tabular"
              placeholder="Optional (default 3)"
              value={buyerId}
              onChange={(e) => setBuyerId(e.target.value)}
            />
          </div>
          <div>
            <Button
              variant="sos"
              size="sm"
              loading={busy}
              onClick={() => runAction(() => onCreateSos({ text: sosText, buyer: buyerId }))}
            >
              Send POST /sos
            </Button>
          </div>
        </section>

        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title mono">2. GET /sos/&#123;id&#125;</h3>
            <StatusBadge variant="info">Get Status</StatusBadge>
          </div>
          <div className="field">
            <label className="field-label" htmlFor="api-get-id">
              id
            </label>
            <input
              id="api-get-id"
              type="number"
              min="1"
              className="input tabular"
              value={requestId}
              onChange={(e) => setRequestId(e.target.value)}
            />
          </div>
          <div>
            <Button
              variant="primary"
              size="sm"
              loading={busy}
              onClick={() => runAction(() => onGetStatus(requestId))}
            >
              Send GET /sos/{requestId || "{id}"}
            </Button>
          </div>
        </section>

        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title mono">3. POST /sos/&#123;id&#125;/reply</h3>
            <StatusBadge variant="demo">Seller Reply</StatusBadge>
          </div>
          <div className="grid-2">
            <div className="field">
              <label className="field-label" htmlFor="api-reply-id">
                id
              </label>
              <input
                id="api-reply-id"
                type="number"
                min="1"
                className="input tabular"
                value={requestId}
                onChange={(e) => setRequestId(e.target.value)}
              />
            </div>
            <div className="field">
              <label className="field-label" htmlFor="api-reply-seller">
                seller
              </label>
              <input
                id="api-reply-seller"
                type="number"
                min="1"
                className="input tabular"
                value={sellerId}
                onChange={(e) => setSellerId(e.target.value)}
              />
            </div>
          </div>
          <div className="grid-2">
            <div className="field">
              <label className="field-label" htmlFor="api-reply-yes">
                yes
              </label>
              <select
                id="api-reply-yes"
                className="select"
                value={String(replyYes)}
                onChange={(e) => setReplyYes(e.target.value === "true")}
              >
                <option value="true">true</option>
                <option value="false">false</option>
              </select>
            </div>
            <div className="field">
              <label className="field-label" htmlFor="api-reply-price">
                price
              </label>
              <input
                id="api-reply-price"
                type="number"
                min="0"
                step="any"
                className="input tabular"
                value={replyPrice}
                disabled={!replyYes}
                onChange={(e) => setReplyPrice(e.target.value)}
              />
            </div>
          </div>
          <div>
            <Button
              variant="primary"
              size="sm"
              loading={busy}
              onClick={() =>
                runAction(() =>
                  onSubmitReply(requestId, {
                    seller: sellerId,
                    yes: replyYes,
                    price: replyYes ? Number(replyPrice) : 0,
                  })
                )
              }
            >
              Send POST /sos/{requestId || "{id}"}/reply
            </Button>
          </div>
        </section>

        <section className="card stack">
          <div className="row-between">
            <h3 className="card-title mono">4. POST /sos/&#123;id&#125;/accept/&#123;seller&#125;</h3>
            <StatusBadge variant="accepted">Accept Offer</StatusBadge>
          </div>
          <div className="grid-2">
            <div className="field">
              <label className="field-label" htmlFor="api-accept-id">
                id
              </label>
              <input
                id="api-accept-id"
                type="number"
                min="1"
                className="input tabular"
                value={requestId}
                onChange={(e) => setRequestId(e.target.value)}
              />
            </div>
            <div className="field">
              <label className="field-label" htmlFor="api-accept-seller">
                seller
              </label>
              <input
                id="api-accept-seller"
                type="number"
                min="1"
                className="input tabular"
                value={sellerId}
                onChange={(e) => setSellerId(e.target.value)}
              />
            </div>
          </div>
          <div>
            <Button
              variant="success"
              size="sm"
              loading={busy}
              onClick={() => runAction(() => onAcceptOffer(requestId, sellerId))}
            >
              Send POST /sos/{requestId || "{id}"}/accept/{sellerId || "{seller}"}
            </Button>
          </div>
        </section>
      </div>

      <section className="card stack" aria-label="Last Operation Result">
        <div className="row-between">
          <h3 className="card-title">Last Operation &amp; Raw JSON</h3>
          {lastOperation && (
            <div className="row">
              <StatusBadge variant={lastOperation.ok ? "accepted" : "error"}>
                HTTP {lastOperation.status || "ERR"}
              </StatusBadge>
              <span className="mono" style={{ fontSize: "12px", color: "var(--text-secondary)" }}>
                {lastOperation.method} {lastOperation.path}
              </span>
            </div>
          )}
        </div>

        {!lastOperation ? (
          <p style={{ fontSize: "13px", color: "var(--text-muted)" }}>
            Trigger any endpoint above to inspect the live HTTP status and JSON response from the backend.
          </p>
        ) : (
          <>
            <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              Executed at {lastOperation.timestamp}
            </span>
            <pre className="json-viewer">
              {JSON.stringify(
                lastOperation.data ?? { error: lastOperation.error },
                null,
                2
              )}
            </pre>
          </>
        )}
      </section>
    </div>
  );
}
