// @vitest-environment node
import { describe, expect, it } from "vitest";
import { arrangeRates, DEFAULT_ARRANGEMENT, sortedBy } from "./arrangeRates";

const RATES = { USD: 1.07, AUD: 1.65, GBP: 0.83, SEK: 11.2 };

function codes(changes: Partial<typeof DEFAULT_ARRANGEMENT>) {
  return arrangeRates(RATES, { ...DEFAULT_ARRANGEMENT, ...changes }).map(([code]) => code);
}

describe("arrangeRates", () => {
  it.each([
    ["", ["AUD", "GBP", "SEK", "USD"]],
    ["  ", ["AUD", "GBP", "SEK", "USD"]],
    ["usd", ["USD"]],
    ["US Dollar", ["USD"]],
    [" DOLLAR ", ["AUD", "USD"]],
    ["kron", ["SEK"]],
    ["x", []],
  ])("%j finds %j", (search, found) => {
    expect(codes({ search })).toEqual(found);
  });

  it.each([
    ["currency", false, ["AUD", "GBP", "SEK", "USD"]],
    ["currency", true, ["USD", "SEK", "GBP", "AUD"]],
    ["rate", false, ["GBP", "USD", "AUD", "SEK"]],
    ["rate", true, ["SEK", "AUD", "USD", "GBP"]],
  ] as const)("sorts by %s, descending %s", (sort, descending, sorted) => {
    expect(codes({ sort, descending })).toEqual(sorted);
  });
});

describe("sortedBy", () => {
  it("starts a new column in ascending order and keeps the search", () => {
    const byCode = { search: "dollar", sort: "currency", descending: true } as const;

    expect(sortedBy(byCode, "rate")).toEqual({
      search: "dollar",
      sort: "rate",
      descending: false,
    });
  });

  it("turns the order of the same column around", () => {
    const once = sortedBy(DEFAULT_ARRANGEMENT, "currency");

    expect(once.descending).toBe(true);
    expect(sortedBy(once, "currency").descending).toBe(false);
  });
});
