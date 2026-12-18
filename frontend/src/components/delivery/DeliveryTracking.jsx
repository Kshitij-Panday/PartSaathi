import { useEffect, useState } from "react";
import { apiRequest } from "../../services/apiClient.js";
import { haversineDistanceKm } from "../../utils/deliveryGeo.js";
import DeliveryMap from "./DeliveryMap.jsx";
import DeliveryTimeline from "./DeliveryTimeline.jsx";

// Only mounted for a closed order in the buyer or winning supplier workspace.
export default function DeliveryTracking({ orderId }) {
  const [tracking, setTracking] = useState(null);
  const [error, setError] = useState(false);
  useEffect(() => {
    let stopped = false;
    let timer;
    async function refresh() {
      try {
        const { data } = await apiRequest("/api/deliveries/order/" + orderId);
        if (stopped) return;
        setError(false);
        setTracking(data);
        if (!data || data.status === "DELIVERED") return;
        timer = setTimeout(refresh, 2000);
      } catch (err) {
        if (stopped) return;
        setError(true);
        if (![401, 403, 404].includes(err.status)) timer = setTimeout(refresh, 5000);
      }
    }
    refresh();
    return () => { stopped = true; clearTimeout(timer); };
  }, [orderId]);

  if (error) return <div className="alert alert-error">Delivery tracking unavailable. Refresh the order to retry.</div>;
  if (!tracking || tracking.orderId !== orderId) return null;
  const { pickup, destination, progress, rider, status, etaSeconds } = tracking;
  const km = haversineDistanceKm(pickup.lat, pickup.lng, destination.lat, destination.lng);
  return (
    <section className="card stack" aria-label="Simulated delivery">
      <div className="row-between" style={{ flexWrap: "wrap", gap: 12 }}>
        <div>
          <h2 className="card-title">Simulated delivery · SOS #{orderId}</h2>
          <p className="card-subtitle">Synthetic locations within a 10 km cluster · Accelerated demo · No live GPS</p>
        </div>
        <strong role="status">{status === "DELIVERED" ? "Delivered" : etaSeconds === 0 ? "At destination" : "Demo ETA " + etaSeconds + "s"}</strong>
      </div>
      <DeliveryTimeline status={status} />
      <div style={{ maxWidth: 900, width: "100%", margin: "auto" }}>
        <DeliveryMap progress={progress} />
      </div>
      <div className="row-between" style={{ flexWrap: "wrap", gap: 10 }}>
        <div><strong>{rider.name}</strong><div className="field-hint">{rider.vehicle}</div></div>
        <strong>{km.toFixed(1)} km straight-line distance</strong>
        <span>{Math.round(progress * 100)}% of route</span>
      </div>
    </section>
  );
}
