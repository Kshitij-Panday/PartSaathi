import { useEffect, useState } from "react";
import Button from "../components/common/Button.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import DeliveryMap from "../components/delivery/DeliveryMap.jsx";
import DeliveryTimeline from "../components/delivery/DeliveryTimeline.jsx";
import {
  confirmDeliveryWithOtp,
  createDelivery,
  getDeliveryByOrder,
  getDeliveryTracking,
  getDevOtp,
  listDeliveries,
  updateDeliveryMethod,
} from "../services/deliveryApi.js";

const METHOD_OPTIONS = [
  {
    value: "THIRD_PARTY",
    label: "Third-Party Courier (Simulated Demo)",
    hint: "Assigns a simulated rider with live route tracking on OpenStreetMap.",
  },
  {
    value: "BUYER_PICKUP",
    label: "Buyer Pickup",
    hint: "Collect directly from the seller. No rider assigned; confirm with OTP.",
  },
  {
    value: "SELLER_DELIVERY",
    label: "Seller-Arranged Delivery",
    hint: "Seller manages transport independently and updates delivery progress.",
  },
];

export default function DeliveryTrackingPage({ activeRequest, onNavigate }) {
  const [deliveries, setDeliveries] = useState([]);
  const [selectedDeliveryId, setSelectedDeliveryId] = useState(null);
  const [tracking, setTracking] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [selectedMethod, setSelectedMethod] = useState("THIRD_PARTY");
  const [otpInput, setOtpInput] = useState("");
  const [devOtp, setDevOtp] = useState(null);

  async function refreshAll(preferredDeliveryId = selectedDeliveryId) {
    setError("");
    try {
      const listRes = await listDeliveries();
      const rows = listRes.data || [];
      setDeliveries(rows);

      let targetId = preferredDeliveryId;
      if (!targetId && activeRequest?.id) {
        const forActive = rows.find((d) => d.orderId === activeRequest.id);
        if (forActive) targetId = forActive.id;
      }
      if (!targetId && rows.length > 0) {
        targetId = rows[0].id;
      }
      setSelectedDeliveryId(targetId || null);

      if (targetId) {
        const trackRes = await getDeliveryTracking(targetId);
        setTracking(trackRes.data);
      } else {
        setTracking(null);
      }
    } catch (err) {
      setError(err.message || "Failed to load deliveries.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    refreshAll();
  }, [activeRequest?.id]);

  // Poll every 5 seconds while delivery is active (non-terminal).
  useEffect(() => {
    const status = tracking?.delivery?.status;
    if (!selectedDeliveryId || !status || status === "DELIVERED" || status === "CANCELLED") {
      return undefined;
    }
    const timer = setInterval(async () => {
      try {
        const trackRes = await getDeliveryTracking(selectedDeliveryId);
        setTracking(trackRes.data);
        if (trackRes.data?.delivery) {
          setDeliveries((prev) =>
            prev.map((d) => (d.id === trackRes.data.delivery.id ? trackRes.data.delivery : d))
          );
        }
      } catch {
        // Ignore transient polling error; manual refresh remains available.
      }
    }, 5000);
    return () => clearInterval(timer);
  }, [selectedDeliveryId, tracking?.delivery?.status]);

  async function handleCreateDelivery() {
    if (!activeRequest?.id) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const res = await createDelivery(activeRequest.id, { method: selectedMethod });
      setNotice(`Delivery #${res.data.id} created (${res.data.method}).`);
      await refreshAll(res.data.id);
    } catch (err) {
      if (err.status === 409) {
        try {
          const existing = await getDeliveryByOrder(activeRequest.id);
          await refreshAll(existing.data.id);
          return;
        } catch {
          // Fall through to error display.
        }
      }
      setError(err.message || "Could not create delivery.");
    } finally {
      setBusy(false);
    }
  }

  async function handleChangeMethod(nextMethod) {
    if (!tracking?.delivery) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const res = await updateDeliveryMethod(tracking.delivery.id, nextMethod);
      setNotice(`Delivery method updated to ${res.data.method}.`);
      await refreshAll(res.data.id);
    } catch (err) {
      setError(err.message || "Could not update delivery method.");
    } finally {
      setBusy(false);
    }
  }

  async function handleConfirmOtp(event) {
    event.preventDefault();
    if (!tracking?.delivery) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const res = await confirmDeliveryWithOtp(tracking.delivery.id, otpInput);
      setOtpInput("");
      setDevOtp(null);
      setNotice(`Delivery #${res.data.id} confirmed and marked DELIVERED.`);
      await refreshAll(res.data.id);
    } catch (err) {
      setError(err.message || "OTP verification failed.");
    } finally {
      setBusy(false);
    }
  }

  async function handleFetchDevOtp() {
    if (!tracking?.delivery) return;
    setError("");
    try {
      const res = await getDevOtp(tracking.delivery.id);
      setDevOtp(res.data);
    } catch (err) {
      setDevOtp(null);
      setError(err.message || "Demo OTP is unavailable.");
    }
  }

  const delivery = tracking?.delivery || null;
  const activeAccepted = activeRequest && activeRequest.accepted != null;
  const hasDeliveryForActive =
    activeAccepted && deliveries.some((d) => d.orderId === activeRequest.id);

  if (loading) {
    return (
      <div className="card">
        <LoadingSpinner label="Loading delivery tracking..." />
      </div>
    );
  }

  return (
    <div className="stack">
      {error && <ErrorMessage message={error} onDismiss={() => setError("")} />}
      {notice && (
        <div className="alert alert-success" role="status">
          <span>{notice}</span>
        </div>
      )}

      {activeAccepted && !hasDeliveryForActive && (
        <section className="card stack">
          <div>
            <h2 className="card-title">
              Create Delivery for SOS #{activeRequest.id} ({activeRequest.part})
            </h2>
            <p className="card-subtitle">
              Offer accepted. Choose how this spare part will be fulfilled.
            </p>
          </div>
          <div className="stack" style={{ gap: "8px" }}>
            {METHOD_OPTIONS.map((opt) => (
              <label
                key={opt.value}
                className="row"
                style={{
                  gap: "10px",
                  padding: "10px",
                  border: "1px solid var(--border)",
                  borderRadius: "8px",
                  cursor: "pointer",
                }}
              >
                <input
                  type="radio"
                  name="deliveryMethod"
                  value={opt.value}
                  checked={selectedMethod === opt.value}
                  onChange={() => setSelectedMethod(opt.value)}
                />
                <div>
                  <strong>{opt.label}</strong>
                  <div style={{ fontSize: "12px", color: "var(--text-muted)" }}>{opt.hint}</div>
                </div>
              </label>
            ))}
          </div>
          <div className="row">
            <Button variant="primary" loading={busy} onClick={handleCreateDelivery}>
              Create Delivery
            </Button>
          </div>
        </section>
      )}

      {deliveries.length > 0 && (
        <section className="card row-between" style={{ flexWrap: "wrap", gap: "10px" }}>
          <div className="row" style={{ flexWrap: "wrap", gap: "8px" }}>
            <span style={{ fontSize: "13px", color: "var(--text-muted)" }}>Your Deliveries:</span>
            {deliveries.map((d) => (
              <Button
                key={d.id}
                size="sm"
                variant={selectedDeliveryId === d.id ? "primary" : "secondary"}
                onClick={() => {
                  setDevOtp(null);
                  refreshAll(d.id);
                }}
              >
                #{d.id} · SOS #{d.orderId} ({d.status})
              </Button>
            ))}
          </div>
          <Button size="sm" variant="secondary" onClick={() => refreshAll(selectedDeliveryId)}>
            Refresh
          </Button>
        </section>
      )}

      {!delivery ? (
        <EmptyState
          title="No delivery selected"
          description="Accept a seller offer on an SOS request first, then create a delivery to track fulfillment."
          action={
            onNavigate ? (
              <Button variant="primary" onClick={() => onNavigate("active")}>
                Go to Active SOS
              </Button>
            ) : null
          }
        />
      ) : (
        <>
          <section className="card stack">
            <div className="row-between" style={{ flexWrap: "wrap", gap: "10px" }}>
              <div>
                <h2 className="card-title">
                  Delivery #{delivery.id} · SOS #{delivery.orderId}{" "}
                  {delivery.publicRef ? `(${delivery.publicRef})` : ""}
                </h2>
                <p className="card-subtitle">
                  Part: <strong className="mono">{delivery.partDescription}</strong> · Seller:{" "}
                  <strong>{delivery.sellerName}</strong>
                </p>
              </div>
              <div className="row" style={{ gap: "8px" }}>
                <StatusBadge variant={delivery.status === "DELIVERED" ? "yes" : "info"}>
                  {delivery.status}
                </StatusBadge>
                <StatusBadge variant="neutral">{delivery.method}</StatusBadge>
              </div>
            </div>

            <DeliveryTimeline status={delivery.status} method={delivery.method} />

            <div className="grid-2" style={{ gap: "12px", fontSize: "13px" }}>
              <div style={{ padding: "10px", background: "var(--surface-muted, #f8fafc)", borderRadius: "8px" }}>
                <div style={{ color: "var(--text-muted)" }}>Pickup Location</div>
                <strong>{delivery.pickupAddress}</strong>
              </div>
              <div style={{ padding: "10px", background: "var(--surface-muted, #f8fafc)", borderRadius: "8px" }}>
                <div style={{ color: "var(--text-muted)" }}>Destination</div>
                <strong>{delivery.destinationAddress}</strong>
              </div>
            </div>

            {(delivery.status === "CREATED" ||
              delivery.status === "PICKUP_PENDING" ||
              delivery.status === "READY_FOR_PICKUP") && (
              <div className="row" style={{ flexWrap: "wrap", gap: "8px" }}>
                <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
                  Switch delivery method:
                </span>
                {METHOD_OPTIONS.map((opt) => (
                  <Button
                    key={opt.value}
                    size="sm"
                    variant={delivery.method === opt.value ? "primary" : "secondary"}
                    disabled={busy || delivery.method === opt.value}
                    onClick={() => handleChangeMethod(opt.value)}
                  >
                    {opt.value}
                  </Button>
                ))}
              </div>
            )}

            <div style={{ fontSize: "12px", color: "var(--text-muted)" }}>
              {tracking?.providerDisclosure}
            </div>
          </section>

          {delivery.method === "BUYER_PICKUP" && (
            <section className="card stack">
              <h3 className="card-title">Buyer Pickup Instructions</h3>
              <p style={{ margin: 0, fontSize: "14px" }}>
                No rider is assigned for Buyer Pickup. Wait for <strong>{delivery.sellerName}</strong>{" "}
                to mark the part <strong>READY_FOR_PICKUP</strong>, collect it at{" "}
                <strong>{delivery.pickupAddress}</strong>, and confirm handover below using your
                4-digit OTP.
              </p>
            </section>
          )}

          {delivery.method === "SELLER_DELIVERY" && (
            <section className="card stack">
              <h3 className="card-title">Seller-Arranged Delivery</h3>
              <p style={{ margin: 0, fontSize: "14px" }}>
                <strong>{delivery.sellerName}</strong> is arranging transport directly. Status updates
                are provided by the seller; live GPS tracking is not shown for seller-arranged
                transport.
              </p>
            </section>
          )}

          {delivery.method === "THIRD_PARTY" && (
            <section className="card stack">
              <div className="row-between" style={{ flexWrap: "wrap", gap: "8px" }}>
                <div>
                  <h3 className="card-title">Simulated Rider & Live Route Map</h3>
                  {delivery.assignment && (
                    <p className="card-subtitle">
                      Rider: <strong>{delivery.assignment.riderName}</strong> · Vehicle:{" "}
                      <strong>{delivery.assignment.vehicleType}</strong> · ID:{" "}
                      <span className="mono">{delivery.assignment.simulatedRiderId}</span>
                    </p>
                  )}
                </div>
                {delivery.estimatedArrivalAt && (
                  <div style={{ fontSize: "12px", color: "var(--text-muted)" }}>
                    Est. Arrival:{" "}
                    <strong>{new Date(delivery.estimatedArrivalAt).toLocaleTimeString()}</strong>
                  </div>
                )}
              </div>

              <DeliveryMap
                pickupLat={delivery.pickupLat}
                pickupLng={delivery.pickupLng}
                pickupAddress={delivery.pickupAddress}
                destinationLat={delivery.destinationLat}
                destinationLng={delivery.destinationLng}
                destinationAddress={delivery.destinationAddress}
                currentLocation={tracking?.currentLocation}
                riderName={delivery.assignment?.riderName}
                vehicleType={delivery.assignment?.vehicleType}
              />
            </section>
          )}

          {delivery.status !== "DELIVERED" && delivery.status !== "CANCELLED" && (
            <section className="card stack">
              <div className="row-between" style={{ flexWrap: "wrap", gap: "8px" }}>
                <div>
                  <h3 className="card-title">4-Digit OTP Delivery Confirmation</h3>
                  <p className="card-subtitle">
                    Enter the 4-digit OTP after receiving the part to complete delivery. Remaining
                    attempts: <strong>{delivery.otpAttemptsRemaining}</strong>.
                  </p>
                </div>
                <Button size="sm" variant="secondary" onClick={handleFetchDevOtp}>
                  Show Demo OTP (Dev Only)
                </Button>
              </div>

              {devOtp && (
                <div className="alert alert-info" role="status">
                  <span>
                    Demo OTP: <strong className="mono">{devOtp.otp}</strong> ({devOtp.note})
                  </span>
                </div>
              )}

              <form className="row" onSubmit={handleConfirmOtp} style={{ gap: "10px" }}>
                <input
                  type="text"
                  inputMode="numeric"
                  pattern="\d{4}"
                  maxLength={4}
                  className="input mono"
                  placeholder="Enter 4-digit OTP"
                  value={otpInput}
                  onChange={(e) => setOtpInput(e.target.value.replace(/\D/g, "").slice(0, 4))}
                  style={{ maxWidth: "180px" }}
                  required
                />
                <Button type="submit" variant="primary" loading={busy} disabled={otpInput.length !== 4}>
                  Verify OTP & Complete Delivery
                </Button>
              </form>
            </section>
          )}
        </>
      )}
    </div>
  );
}
