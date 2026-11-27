import assert from "node:assert/strict";
import test from "node:test";
import { calculateRoundedMinutes, formatElapsedTime } from "../src/utils/timer.js";

test("timer duration rounds to the nearest whole minute with a one-minute minimum", () => {
  assert.equal(calculateRoundedMinutes(1000, 1000), 1);
  assert.equal(calculateRoundedMinutes(0, 29_999), 1);
  assert.equal(calculateRoundedMinutes(0, 30_000), 1);
  assert.equal(calculateRoundedMinutes(0, 90_000), 2);
});

test("timer duration rejects invalid or reversed timestamps", () => {
  assert.throws(() => calculateRoundedMinutes(100, 99), RangeError);
  assert.throws(() => calculateRoundedMinutes(Number.NaN, 100), RangeError);
});

test("elapsed time formats as zero-padded hours, minutes, and seconds", () => {
  assert.equal(formatElapsedTime(0), "00:00:00");
  assert.equal(formatElapsedTime(3_661_000), "01:01:01");
});
