import test from "node:test";
import assert from "node:assert/strict";
import { haversineDistanceKm, routePoint } from "../src/utils/deliveryGeo.js";

test("all synthetic hub offsets stay within the Nagpur cluster", () => {
  for (let i = 0; i < 5; i++) for (let j = 0; j < 5; j++) {
    const a = i * 0.0025, b = j * 0.0025;
    const km = haversineDistanceKm(21.1245 + a, 78.9845 + a, 21.089 + b, 79.048 + b);
    assert.ok(km > 6 && km < 10);
  }
});

test("rider moves along the schematic and stops at the destination", () => {
  assert.deepEqual(routePoint(-1), [100, 93]);
  assert.deepEqual(routePoint(1.5), [700, 219]);
  for (let i = 0; i < 40; i++) {
    assert.ok(routePoint(i / 40)[0] < routePoint((i + 1) / 40)[0]);
  }
});
