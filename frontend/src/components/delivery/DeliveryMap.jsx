import { useEffect, useMemo, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { MapContainer, Marker, Polyline, Popup, TileLayer, useMap } from "react-leaflet";
import { fetchOsrmRoute } from "../../services/deliveryApi.js";

function makeBadgeIcon(label, bg) {
  return L.divIcon({
    className: "ps-map-pin",
    html: `<div style="background:${bg};color:#fff;padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;white-space:nowrap;border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,0.3);">${label}</div>`,
    iconSize: [70, 24],
    iconAnchor: [35, 12],
  });
}

function FitRouteBounds({ points }) {
  const map = useMap();

  useEffect(() => {
    const refit = () => {
      map.invalidateSize({ animate: false });
      if (points.length >= 2) {
        map.fitBounds(points, { padding: [36, 36] });
      }
    };

    refit();

    const container = map.getContainer();
    let frameId = null;
    const scheduleRefit = () => {
      if (frameId !== null) {
        cancelAnimationFrame(frameId);
      }
      frameId = requestAnimationFrame(() => {
        frameId = null;
        refit();
      });
    };

    let observer = null;
    if (typeof ResizeObserver !== "undefined" && container) {
      observer = new ResizeObserver(scheduleRefit);
      observer.observe(container);
    } else {
      window.addEventListener("resize", scheduleRefit);
    }

    return () => {
      if (frameId !== null) {
        cancelAnimationFrame(frameId);
      }
      if (observer) {
        observer.disconnect();
      } else {
        window.removeEventListener("resize", scheduleRefit);
      }
    };
  }, [map, points]);

  return null;
}

export default function DeliveryMap({
  pickupLat,
  pickupLng,
  pickupAddress,
  destinationLat,
  destinationLng,
  destinationAddress,
  currentLocation,
  riderName,
  vehicleType,
}) {
  const [routeInfo, setRouteInfo] = useState(null);
  const [gpsLocation, setGpsLocation] = useState(null);
  const [gpsError, setGpsError] = useState("");

  useEffect(() => {
    let cancelled = false;
    fetchOsrmRoute(pickupLat, pickupLng, destinationLat, destinationLng).then((res) => {
      if (!cancelled) {
        setRouteInfo(res);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [pickupLat, pickupLng, destinationLat, destinationLng]);

  const pickupIcon = useMemo(() => makeBadgeIcon("Pickup", "#d97706"), []);
  const destIcon = useMemo(() => makeBadgeIcon("Factory", "#2563eb"), []);
  const riderIcon = useMemo(() => makeBadgeIcon("Rider (Sim)", "#16a34a"), []);
  const gpsIcon = useMemo(() => makeBadgeIcon("My GPS", "#7c3aed"), []);

  const routeCoords = routeInfo?.coordinates || [
    [pickupLat, pickupLng],
    [destinationLat, destinationLng],
  ];

  const riderLat = currentLocation?.latitude ?? pickupLat;
  const riderLng = currentLocation?.longitude ?? pickupLng;

  function handleRequestGps() {
    setGpsError("");
    if (!navigator?.geolocation) {
      setGpsError("Browser geolocation is not supported on this device.");
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setGpsLocation({
          latitude: pos.coords.latitude,
          longitude: pos.coords.longitude,
        });
      },
      () => {
        setGpsError("Location permission denied or unavailable. Continuing with demo coordinates.");
      },
      { timeout: 5000 }
    );
  }

  return (
    <div className="stack" style={{ gap: "10px" }}>
      <div className="row-between" style={{ flexWrap: "wrap", gap: "8px" }}>
        <div className="row" style={{ gap: "12px", fontSize: "13px" }}>
          <span className="badge badge-info">SIMULATED DELIVERY — DEMO</span>
          {routeInfo && (
            <span>
              Route: <strong>{routeInfo.distanceKm} km</strong> · Est.{" "}
              <strong>{routeInfo.durationMin} min</strong>
              {routeInfo.fallback && " (Direct fallback — OSRM unavailable)"}
            </span>
          )}
        </div>
        <button type="button" className="btn btn-secondary btn-sm" onClick={handleRequestGps}>
          Use Optional Browser GPS
        </button>
      </div>

      {gpsError && (
        <div style={{ fontSize: "12px", color: "var(--text-muted)" }} role="status">
          {gpsError}
        </div>
      )}

      <div style={{ height: "340px", width: "100%", borderRadius: "10px", overflow: "hidden", border: "1px solid var(--border)" }}>
        <MapContainer
          center={[pickupLat, pickupLng]}
          zoom={13}
          style={{ height: "100%", width: "100%" }}
        >
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <FitRouteBounds points={routeCoords} />
          <Polyline positions={routeCoords} color="#2563eb" weight={4} opacity={0.75} />

          <Marker position={[pickupLat, pickupLng]} icon={pickupIcon}>
            <Popup>
              <strong>Seller Pickup (Demo)</strong>
              <div>{pickupAddress}</div>
            </Popup>
          </Marker>

          <Marker position={[destinationLat, destinationLng]} icon={destIcon}>
            <Popup>
              <strong>Buyer Destination (Demo)</strong>
              <div>{destinationAddress}</div>
            </Popup>
          </Marker>

          <Marker position={[riderLat, riderLng]} icon={riderIcon}>
            <Popup>
              <strong>{riderName || "Simulated Rider"}</strong>
              <div>{vehicleType || "Demo Vehicle"}</div>
              <div>
                {riderLat.toFixed(5)}, {riderLng.toFixed(5)}
              </div>
            </Popup>
          </Marker>

          {gpsLocation && (
            <Marker position={[gpsLocation.latitude, gpsLocation.longitude]} icon={gpsIcon}>
              <Popup>Your Browser GPS Location</Popup>
            </Marker>
          )}
        </MapContainer>
      </div>
    </div>
  );
}
