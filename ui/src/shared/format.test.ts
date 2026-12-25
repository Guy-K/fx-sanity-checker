// @vitest-environment node
import { describe, expect, it } from "vitest";
import { currencyName, formatBps, formatDate, formatRate } from "./format";

describe("formatRate", () => {
  it.each([
    [1.0695, "1.0695"],
    [19709.66, "19,709.66"],
    [0.000050736, "0.000050736"],
    [206.89696361, "206.89696"],
    [0, "0"],
  ])("%d is %s", (rate, text) => {
    expect(formatRate(rate)).toBe(text);
  });
});

describe("formatBps", () => {
  it.each([
    [1.870032725572698, "1.87"],
    [-1.87, "-1.87"],
    [20.004, "20"],
    [1.236, "1.24"],
    [1266.94, "1,266.94"],
    [0, "0"],
  ])("%d is %s", (bps, text) => {
    expect(formatBps(bps)).toBe(text);
  });
});

it("formatDate writes the month in words", () => {
  expect(formatDate("2026-12-04")).toBe("4 December 2026");
});

describe("currencyName", () => {
  it("names a currency", () => {
    expect(currencyName("USD")).toBe("US Dollar");
  });

  it("names a currency that is no longer in use", () => {
    expect(currencyName("CYP")).toBe("Cypriot Pound");
  });

  it("gives the code when there is no name", () => {
    expect(currencyName("QQQ")).toBe("QQQ");
  });
});
