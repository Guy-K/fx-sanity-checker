// @vitest-environment node
import { describe, expect, it } from "vitest";
import { type QuoteInput, validateQuote } from "./validateQuote";

const NOW = new Date("2026-12-25T10:00:00Z");
const INPUT: QuoteInput = {
  base: "EUR",
  quote: "USD",
  bid: "1.0694",
  ask: "1.0696",
  useCurrentTime: true,
  time: "",
};

function check(changes: Partial<QuoteInput>) {
  return validateQuote({ ...INPUT, ...changes }, NOW);
}

describe("validateQuote", () => {
  it("builds the quote, stamped with the current time", () => {
    expect(check({})).toEqual({
      quote: { pair: "EURUSD", bid: 1.0694, ask: 1.0696, timestamp: NOW },
    });
  });

  it("uses the entered time, read as local time", () => {
    expect(check({ useCurrentTime: false, time: "2026-12-24T09:30:15" })).toMatchObject({
      quote: { timestamp: new Date(2026, 11, 24, 9, 30, 15) },
    });
  });

  it.each(["", "not a time"])("asks for a time when the entered one is %j", (time) => {
    expect(check({ useCurrentTime: false, time })).toEqual({
      errors: { timestamp: "Enter the date and time of the quote" },
    });
  });

  it("asks for two different currencies", () => {
    expect(check({ quote: "EUR" })).toEqual({
      errors: { pair: "Choose two different currencies" },
    });
  });

  it("reports every problem at once", () => {
    expect(
      check({ quote: "EUR", bid: "", ask: "x", useCurrentTime: false, time: "" }),
    ).toHaveProperty("errors", {
      pair: expect.any(String),
      bid: expect.any(String),
      ask: expect.any(String),
      timestamp: expect.any(String),
    });
  });
});

describe("a price", () => {
  it.each([
    ["1.0694", 1.0694],
    ["  1.0694 ", 1.0694],
    [".5", 0.5],
    ["5.", 5],
    ["173", 173],
    ["0", 0],
    ["-1.2", -1.2],
    ["1,0694", 1.0694],
    ["173,21", 173.21],
    ["0,123", 0.123],
    ["1234,567", 1234.567],
    ["1.069400000000000000000", 1.0694],
    ["0.000050736", 0.000050736],
    ["123456789012345", 123456789012345],
    ["1.23456789012345", 1.23456789012345],
    ["0.0000000000000001", 1e-16],
  ])("%j is read as %d", (bid, value) => {
    expect(check({ bid })).toMatchObject({ quote: { bid: value } });
  });

  it.each([
    ["", "Enter a price"],
    ["   ", "Enter a price"],
    ["abc", "Enter a number, such as 1.0841"],
    [".", "Enter a number, such as 1.0841"],
    ["-", "Enter a number, such as 1.0841"],
    ["1e5", "Enter a number, such as 1.0841"],
    ["1.2.3", "Enter a number, such as 1.0841"],
    ["1,234.5", "Enter a number, such as 1.0841"],
    ["x1.2", "Enter a number, such as 1.0841"],
    ["1.2x", "Enter a number, such as 1.0841"],
    ["1,084", "Is that 1.084 or 1084? Add a zero at the end, or leave out the comma"],
    ["-173,210", "Is that -173.210 or -173210? Add a zero at the end, or leave out the comma"],
    ["1234567890123456", "Use at most 15 digits"],
    ["1.234567890123456", "Use at most 15 digits"],
    ["0.00000000000000001", "Use at most 16 decimal places"],
  ])("%j is refused", (ask, message) => {
    expect(check({ ask })).toEqual({ errors: { ask: message } });
  });
});
