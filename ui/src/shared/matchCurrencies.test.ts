// @vitest-environment node
import { expect, it } from "vitest";
import { matchCurrencies } from "./matchCurrencies";

const CODES = ["USD", "AUD", "GBP", "SEK"];

it.each([
  ["", ["AUD", "GBP", "SEK", "USD"]],
  ["  ", ["AUD", "GBP", "SEK", "USD"]],
  ["usd", ["USD"]],
  ["US Dollar", ["USD"]],
  [" DOLLAR ", ["AUD", "USD"]],
  ["kron", ["SEK"]],
  ["x", []],
])("%j matches %j", (text, matches) => {
  expect(matchCurrencies(CODES, text)).toEqual(matches);
});
