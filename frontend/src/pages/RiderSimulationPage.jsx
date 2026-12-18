import { useEffect, useState } from "react";
import Button from "../components/common/Button.jsx";
import EmptyState from "../components/common/EmptyState.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import {
  confirmPickup,
  listDeliveries,
  updateDeliveryStatus,
} from "../services/deliveryApi.js";

export default function RiderSimulationPage() {
  const [deliveries, setDeliveries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function loadAssigned() {
    setError("");
    try {
      const res = await listDeliveries();
      setDeliveries((res.data || []).filter((d) => d.method === "THIRD_PARTY"));
    } catch (err) {
      setError(err.message || "Failed to load simulated rider assignments.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAssigned();
  }, []);

  async function runStep(deliveryId, actionFn, msg) {
    setBusyId(deliveryId);
    setError("");
    setNotice("");
    try {
      await actionFn();
      setNotice(msg);
      await loadAssigned();
    } catch (err) {
      setError(err.message || "Rider simulation action failed.");
    } finally {
      setBusyId(null);
    }
  }

  if (loading) {
    return (
      <div className="card">
        <LoadingSpinner label="Loading simulated rider console..." />
      </div>
    );
  }

  return (
    <div className="stack">
      <div className="alert alert-info" role="status">
        <span>
          <strong>SIMULATED RIDER CONSOLE — DEMO:</strong> Trigger demo rider milestones for{" "}
          <code>THIRD_PARTY</code> deliveries. Real-world courier apps are not connected.
        </span>
      </div>

      {error && <ErrorMessage message={error} onDismiss={() => setError("")} />}
      {notice && (
        <div className="alert alert-success" role="status">
          <span>{notice}</span>
        </div>
      )}

      <div className="row-between">
        <h2 className="card-title">Assigned Simulated Deliveries ({deliveries.length})</h2>
        <Button size="sm" variant="secondary" onClick={loadAssigned}>
          Refresh
        </Button>
      </div>

      {deliveries.length === 0 ? (
        <EmptyState
          title="No THIRD_PARTY deliveries assigned"
          description="Create a THIRD_PARTY delivery for an accepted SOS order to simulate rider pickup and transit."
        />
      ) : (
        deliveries.map((d) => (
          <section key={d.id} className="card stack">
            <div className="row-between" style={{ flexWrap: "wrap", gap: "8px" }}>
              <div>
                <h3 className="card-title">
                  Delivery #{d.id} · SOS #{d.orderId} ({d.partDescription})
                </h3>
                {d.assignment && (
                  <p className="card-subtitle">
                    Rider: <strong>{d.assignment.riderName}</strong> ·{" "}
                    <strong>{d.assignment.vehicleType}</strong> ·{" "}
                    <span className="mono">{d.assignment.simulatedRiderId}</span>
                  </p>
                )}
              </div>
              <StatusBadge variant={d.status === "DELIVERED" ? "yes" : "info"}>
                {d.status}
              </StatusBadge>
            </div>

            <div className="grid-2" style={{ gap: "10px", fontSize: "13px" }}>
              <div>
                <span style={{ color: "var(--text-muted)" }}>Pickup:</span>{" "}
                <strong>{d.pickupAddress}</strong>
              </div>
              <div>
                <span style={{ color: "var(--text-muted)" }}>Destination:</span>{" "}
                <strong>{d.destinationAddress}</strong>
              </div>
            </div>

            <div className="row" style={{ flexWrap: "wrap", gap: "8px" }}>
              <Button
                size="sm"
                variant="primary"
                loading={busyId === d.id}
                disabled={d.status !== "READY_FOR_PICKUP" || busyId === d.id}
                onClick={() =>
                  runStep(d.id, () => confirmPickup(d.id), `Delivery #${d.id}: Rider confirmed pickup.`)
                }
              >
                Confirm Pickup
              </Button>
              <Button
                size="sm"
                variant="primary"
                loading={busyId === d.id}
                disabled={d.status !== "PICKED_UP" || busyId === d.id}
                onClick={() =>
                  runStep(
                    d.id,
                    () => updateDeliveryStatus(d.id, "IN_TRANSIT"),
                    `Delivery #${d.id}: Rider started transit.`
                  )
                }
              >
                Start Transit
              </Button>
              <Button
                size="sm"
                variant="secondary"
                loading={busyId === d.id}
                disabled={d.status !== "IN_TRANSIT" || busyId === d.id}
                onClick={() =>
                  runStep(
                    d.id,
                    () => updateDeliveryStatus(d.id, "ARRIVED"),
                    `Delivery #${d.id}: Rider marked arrived at destination.`
                  )
                }
              >
                Mark Arrived at Destination
              </Button>
            </div>
          </section>
        ))
      )}
    </div>
  );
}
