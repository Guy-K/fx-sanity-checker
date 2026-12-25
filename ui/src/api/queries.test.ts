// @vitest-environment node
import { QueryClient } from "@tanstack/react-query";
import { describe, expect, it, vi } from "vitest";
import { respondWith, saved } from "../../test/respond";
import { ApiError } from "./client";
import {
  createQueryClient,
  crossRateQuery,
  dailyRatesQuery,
  latestRatesQuery,
  quoteLimitsQuery,
  shouldRetry,
} from "./queries";

describe("latestRatesQuery", () => {
  it("loads the rates for its base and keeps them for five minutes", async () => {
    vi.useFakeTimers({ now: 0 });
    const fetch = respondWith(200, saved("latest-eur"));
    const client = new QueryClient();

    const latest = await client.fetchQuery(latestRatesQuery("EUR"));
    vi.setSystemTime(5 * 60_000 - 1);
    await client.fetchQuery(latestRatesQuery("EUR"));
    expect(fetch).toHaveBeenCalledTimes(1);
    vi.setSystemTime(5 * 60_000);
    await client.fetchQuery(latestRatesQuery("EUR"));

    expect(fetch).toHaveBeenCalledTimes(2);
    expect(latest.rates.USD).toBe(1.0695);
    vi.useRealTimers();
  });

  it("keeps each base apart", async () => {
    const fetch = respondWith(200, saved("latest-eur"));
    const client = new QueryClient();

    await client.fetchQuery(latestRatesQuery("EUR"));
    await client.fetchQuery(latestRatesQuery("USD"));

    expect(fetch.mock.calls.map(([url]) => url)).toEqual([
      "/api/v1/rates/latest?base=EUR",
      "/api/v1/rates/latest?base=USD",
    ]);
  });
});

describe("dailyRatesQuery", () => {
  it("keeps each day and base apart", async () => {
    const fetch = respondWith(200, saved("daily-sunday"));
    const client = new QueryClient();

    await client.fetchQuery(dailyRatesQuery("2026-12-20", "EUR"));
    await client.fetchQuery(dailyRatesQuery("2026-12-20", "EUR"));
    await client.fetchQuery(dailyRatesQuery("2026-12-18", "EUR"));
    await client.fetchQuery(dailyRatesQuery("2026-12-20", "USD"));

    expect(fetch.mock.calls.map(([url]) => url)).toEqual([
      "/api/v1/rates/daily?date=2026-12-20&base=EUR",
      "/api/v1/rates/daily?date=2026-12-18&base=EUR",
      "/api/v1/rates/daily?date=2026-12-20&base=USD",
    ]);
  });
});

describe("crossRateQuery", () => {
  it("keeps each direction of a pair apart", async () => {
    const fetch = respondWith(200, saved("cross-gbp-jpy"));
    const client = new QueryClient();

    await client.fetchQuery(crossRateQuery("GBP", "JPY"));
    await client.fetchQuery(crossRateQuery("GBP", "JPY"));
    await client.fetchQuery(crossRateQuery("JPY", "GBP"));

    expect(fetch.mock.calls.map(([url]) => url)).toEqual([
      "/api/v1/rates/cross?from=GBP&to=JPY",
      "/api/v1/rates/cross?from=JPY&to=GBP",
    ]);
  });
});

describe("quoteLimitsQuery", () => {
  it("keeps each pair apart", async () => {
    const fetch = respondWith(200, saved("limits-eurusd"));
    const client = new QueryClient();

    await client.fetchQuery(quoteLimitsQuery("EURUSD"));
    await client.fetchQuery(quoteLimitsQuery("EURUSD"));
    await client.fetchQuery(quoteLimitsQuery("USDEUR"));

    expect(fetch.mock.calls.map(([url]) => url)).toEqual([
      "/api/v1/quotes/limits?pair=EURUSD",
      "/api/v1/quotes/limits?pair=USDEUR",
    ]);
  });
});

it("the latest rates and a cross rate do not share a cache entry", () => {
  expect(latestRatesQuery("EUR").queryKey).toEqual(["rates", "latest", "EUR"]);
  expect(crossRateQuery("EUR", "USD").queryKey).toEqual(["rates", "cross", "EUR", "USD"]);
});

describe("createQueryClient", () => {
  it("retries with the default delay", () => {
    const { queries } = createQueryClient().getDefaultOptions();

    expect(queries).toEqual({ retry: shouldRetry });
  });

  it("can retry at once", () => {
    const { queries } = createQueryClient({ retryDelay: 0 }).getDefaultOptions();

    expect(queries).toEqual({ retry: shouldRetry, retryDelay: 0 });
  });
});

describe("shouldRetry", () => {
  it.each([
    ["unavailable", true],
    ["unreachable", true],
    ["rejected", false],
    ["unexpected", false],
  ] as const)("after the first %s failure: %s", (kind, expected) => {
    expect(shouldRetry(0, new ApiError(kind, "message"))).toBe(expected);
  });

  it("stops after one retry", () => {
    expect(shouldRetry(1, new ApiError("unavailable", "message"))).toBe(false);
  });

  it("does not retry an error that did not come from the API", () => {
    expect(shouldRetry(0, new Error("bug"))).toBe(false);
  });
});
