import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fetchOsrmRoute, haversineDistanceKm } from "../src/utils/deliveryGeo.js";

test("haversineDistanceKm calculates realistic distance between Nagpur demo hubs", () => {
  const km = haversineDistanceKm(21.1245, 78.9845, 21.0890, 79.0480);
  assert.ok(km > 6 && km < 10, `Expected 6-10 km, got ${km}`);
});

test("fetchOsrmRoute falls back gracefully when OSRM routing fails", async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => {
    throw new Error("Network unavailable");
  };
  try {
    const route = await fetchOsrmRoute(21.1245, 78.9845, 21.0890, 79.0480);
    assert.equal(route.fallback, true);
    assert.equal(route.coordinates.length, 2);
    assert.ok(route.distanceKm > 0);
    assert.ok(route.durationMin >= 5);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("fetchOsrmRoute parses OSRM GeoJSON polyline on success", async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => ({
    ok: true,
    json: async () => ({
      routes: [
        {
          distance: 7700,
          duration: 900,
          geometry: {
            coordinates: [
              [78.9845, 21.1245],
              [79.015, 21.108],
              [79.048, 21.089],
            ],
          },
        },
      ],
    }),
  });
  try {
    const route = await fetchOsrmRoute(21.1245, 78.9845, 21.089, 79.048);
    assert.equal(route.fallback, false);
    assert.equal(route.coordinates.length, 3);
    assert.deepEqual(route.coordinates[0], [21.1245, 78.9845]);
    assert.equal(route.distanceKm, 7.7);
    assert.equal(route.durationMin, 15);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("frontend delivery views include required simulated disclosures and OTP controls", () => {
  const trackingPage = readFileSync(new URL("../src/pages/DeliveryTrackingPage.jsx", import.meta.url), "utf8");
  const riderPage = readFileSync(new URL("../src/pages/RiderSimulationPage.jsx", import.meta.url), "utf8");
  const sellerPanel = readFileSync(new URL("../src/components/delivery/SellerDeliveryPanel.jsx", import.meta.url), "utf8");
  const mapComp = readFileSync(new URL("../src/components/delivery/DeliveryMap.jsx", import.meta.url), "utf8");

  assert.match(trackingPage, /Verify OTP & Complete Delivery/);
  assert.match(trackingPage, /setInterval/);
  assert.match(riderPage, /SIMULATED RIDER CONSOLE — DEMO/);
  assert.match(sellerPanel, /Mark Ready for Pickup/);
  assert.match(mapComp, /SIMULATED DELIVERY — DEMO/);
  assert.match(mapComp, /Direct fallback — OSRM unavailable/);
});
