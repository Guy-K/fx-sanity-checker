// @vitest-environment node
import { describe, expect, it } from "vitest";
import { ageLimits, limitUse } from "./limitUse";

describe("limitUse", () => {
  it.each([
    [0, 20, false, 0, "0% of the limit of 20"],
    [1.87, 20, false, 9, "9% of the limit of 20"],
    // Rounded down, so that only a figure on its limit shows 100%.
    [19.99, 20, false, 99, "99% of the limit of 20"],
    [20, 20, false, 100, "100% of the limit of 20"],
    [20.001, 20, true, 100, "Over the limit of 20"],
    [900, 1000, false, 90, "90% of the limit of 1,000"],
    [0, 0, false, 100, "100% of the limit of 0"],
    // A crossed quote has a negative spread, which uses none of its limit.
    [-1.87, 20, false, 0, "0% of the limit of 20"],
    [0.1, 0, true, 100, "Over the limit of 0"],
  ])("%d of %d, over the limit %s", (value, limit, over, percent, text) => {
    expect(limitUse(value, limit, over)).toEqual({ percent, text });
  });
});

describe("ageLimits", () => {
  it.each([
    [300, 4, "Limits on age: 5 minutes for the quote, 4 days for the reference rate."],
    [60, 1, "Limits on age: 1 minute for the quote, 1 day for the reference rate."],
    [90, 0, "Limits on age: 90 seconds for the quote, 0 days for the reference rate."],
  ])("%d seconds and %d days", (maxQuoteAgeSeconds, maxReferenceAgeDays, text) => {
    expect(ageLimits({ maxQuoteAgeSeconds, maxReferenceAgeDays })).toBe(text);
  });
});
