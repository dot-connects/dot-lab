import { test } from "node:test";
import assert from "node:assert/strict";
import { cleanPark } from "../src/core.js";

// The policy says no coordinates reach the server (operator 2026-12-30: stop taking them): a 1.2.0 dev build that still
// sends one gets its park saved without it.
test("coordinates are dropped, the park still passes", () => {
  const p = cleanPark({ id: 1000, carId: "c_00000001", atMs: 1000, floor: "1F", zone: null, number: null, pillar: null, memo: null, state: "PARKED",
    geo: { lat: 37.5195, lng: 127.122, acc: 8 } }, "c_00000001", 2000);
  assert.equal(p.floor, "1F");
  assert.equal("geo" in p, false);
});
