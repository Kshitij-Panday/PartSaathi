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

// A schematic corridor. Project the same route for both participants.
export function routePoint(progress) {
  const fraction = Math.min(1, Math.max(0, progress));
  const curve = Math.sin(fraction * Math.PI);
  return [100 + 600 * fraction - 14 * curve, 93 + 126 * fraction - 45 * curve];
}
