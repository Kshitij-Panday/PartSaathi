export function haversineDistanceKm(lat1, lng1, lat2, lng2) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const R = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export async function fetchOsrmRoute(pickupLat, pickupLng, destLat, destLng) {
  const fallbackDist = haversineDistanceKm(pickupLat, pickupLng, destLat, destLng);
  const fallbackResult = {
    coordinates: [
      [pickupLat, pickupLng],
      [destLat, destLng],
    ],
    distanceKm: Number(fallbackDist.toFixed(2)),
    durationMin: Math.max(5, Math.round((fallbackDist / 25) * 60)),
    fallback: true,
  };

  if (typeof fetch !== "function") {
    return fallbackResult;
  }

  const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
  const timer = controller ? setTimeout(() => controller.abort(), 4000) : null;
  try {
    const url = `https://router.project-osrm.org/route/v1/driving/${pickupLng},${pickupLat};${destLng},${destLat}?overview=full&geometries=geojson`;
    const response = await fetch(url, controller ? { signal: controller.signal } : {});
    if (!response.ok) {
      return fallbackResult;
    }
    const data = await response.json();
    const route = data?.routes?.[0];
    const coords = route?.geometry?.coordinates;
    if (!Array.isArray(coords) || coords.length === 0) {
      return fallbackResult;
    }
    return {
      coordinates: coords.map(([lng, lat]) => [lat, lng]),
      distanceKm: Number(((route.distance || 0) / 1000).toFixed(2)),
      durationMin: Math.max(1, Math.round((route.duration || 0) / 60)),
      fallback: false,
    };
  } catch {
    return fallbackResult;
  } finally {
    if (timer) clearTimeout(timer);
  }
}
