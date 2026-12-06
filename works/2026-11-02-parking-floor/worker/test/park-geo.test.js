import { test } from "node:test";
import assert from "node:assert/strict";
import { cleanPark } from "../src/core.js";

// 1.2.0 (mockups/v11-car-toys): a park may carry the spot's GPS fix, kept only when the user taps 남기기.
const C = "c_00000001";
const park = (over = {}) => ({ id: 1000, carId: C, atMs: 1000, floor: "1F", state: "PARKED", ...over });
const clean = over => cleanPark(park(over), C, 2000);

test("a valid geo is kept, rounded to 6 decimals", () => {
  assert.deepEqual(clean({ geo: { lat: 37.51951234, lng: 127.12201234, acc: 8 } }).geo, { lat: 37.519512, lng: 127.122012, acc: 8 });
});

test("a bad geo is dropped but the park still passes", () => {
  for (const g of [{ lat: 91, lng: 0, acc: 5 }, { lat: 0, lng: 181, acc: 5 }, { lat: 0, lng: 0, acc: 0 }, { lat: 0, lng: 0, acc: 101 },
                   { lat: "37", lng: 127, acc: 5 }, { lat: NaN, lng: 127, acc: 5 }, "37,127", 5, []]) {
    const p = clean({ geo: g });
    assert.ok(p, JSON.stringify(g)); assert.equal(p.geo, undefined, JSON.stringify(g));
  }
});

test("a park without geo is unchanged", () => {
  assert.equal("geo" in clean({}), false);
  assert.equal("geo" in clean({ geo: null }), false);
});
