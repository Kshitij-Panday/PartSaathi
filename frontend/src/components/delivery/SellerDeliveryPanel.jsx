import { useEffect, useState } from "react";
import Button from "../common/Button.jsx";
import ErrorMessage from "../common/ErrorMessage.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import {
  confirmPickup,
  createDelivery,
  getDeliveryByOrder,
  markPickupReady,
  updateDeliveryStatus,
} from "../../services/deliveryApi.js";

export default function SellerDeliveryPanel({ orderId, requestClosed }) {
  const [delivery, setDelivery] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function loadDelivery() {
    if (!orderId || !requestClosed) {
      setDelivery(null);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const res = await getDeliveryByOrder(orderId);
      setDelivery(res.data);
    } catch (err) {
      if (err.status === 404) {
        setDelivery(null);
      } else {
        setError(err.message || "Could not load delivery details.");
      }
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadDelivery();
  }, [orderId, requestClosed]);

  if (!requestClosed) return null;

  async function runAction(actionFn, message) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const res = await actionFn();
      setDelivery(res.data);
      setNotice(message);
    } catch (err) {
      setError(err.message || "Delivery action failed.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card stack">
      <div className="row-between">
        <div>
          <h3 className="card-title">Seller Delivery Fulfillment (SOS #{orderId})</h3>
          <p className="card-subtitle">
            Prepare the accepted spare part for pickup and update handover progress.
          </p>
        </div>
        {delivery && <StatusBadge variant="info">{delivery.status}</StatusBadge>}
      </div>

      {error && <ErrorMessage message={error} onDismiss={() => setError("")} />}
      {notice && (
        <div className="alert alert-success" role="status">
          <span>{notice}</span>
        </div>
      )}

      {loading ? (
        <span style={{ fontSize: "13px", color: "var(--text-muted)" }}>Checking delivery status...</span>
      ) : !delivery ? (
        <div className="row-between" style={{ flexWrap: "wrap", gap: "10px" }}>
          <span style={{ fontSize: "13px", color: "var(--text-muted)" }}>
            No delivery record created yet for this accepted order.
          </span>
          <Button
            size="sm"
            variant="primary"
            loading={busy}
            onClick={() =>
              runAction(
                () => createDelivery(orderId, { method: "THIRD_PARTY" }),
                "Delivery record created."
              )
            }
          >
            Initialize Delivery
          </Button>
        </div>
      ) : (
        <div className="stack" style={{ gap: "10px" }}>
          <div style={{ fontSize: "13px" }}>
            Method: <strong>{delivery.method}</strong> · Pickup:{" "}
            <strong>{delivery.pickupAddress}</strong>
            {delivery.assignment && (
              <span>
                {" "}
                · Rider: <strong>{delivery.assignment.riderName}</strong> (
                {delivery.assignment.vehicleType})
              </span>
            )}
          </div>

          <div className="row" style={{ flexWrap: "wrap", gap: "8px" }}>
            {delivery.status === "PICKUP_PENDING" && (
              <Button
                size="sm"
                variant="primary"
                loading={busy}
                onClick={() =>
                  runAction(
                    () => markPickupReady(delivery.id),
                    "Marked READY_FOR_PICKUP and generated buyer OTP."
                  )
                }
              >
                Mark Ready for Pickup
              </Button>
            )}

            {delivery.status === "READY_FOR_PICKUP" && (
              <Button
                size="sm"
                variant="primary"
                loading={busy}
                onClick={() =>
                  runAction(() => confirmPickup(delivery.id), "Handover / pickup confirmed.")
                }
              >
                Confirm Handover / Pickup
              </Button>
            )}

            {delivery.status === "PICKED_UP" && delivery.method !== "BUYER_PICKUP" && (
              <Button
                size="sm"
                variant="primary"
                loading={busy}
                onClick={() =>
                  runAction(
                    () => updateDeliveryStatus(delivery.id, "IN_TRANSIT"),
                    "Delivery marked IN_TRANSIT."
                  )
                }
              >
                Start Transit
              </Button>
            )}

            {delivery.status === "IN_TRANSIT" && delivery.method === "SELLER_DELIVERY" && (
              <Button
                size="sm"
                variant="primary"
                loading={busy}
                onClick={() =>
                  runAction(
                    () => updateDeliveryStatus(delivery.id, "ARRIVED"),
                    "Delivery marked ARRIVED."
                  )
                }
              >
                Mark Arrived
              </Button>
            )}

            <Button size="sm" variant="secondary" onClick={loadDelivery} disabled={busy}>
              Refresh
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
