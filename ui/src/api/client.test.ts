// @vitest-environment node
import { describe, expect, it, vi } from "vitest";
import { respondWith, saved } from "../../test/respond";
import {
  ApiError,
  checkQuote,
  getCrossRate,
  getDailyRates,
  getLatestRates,
  getQuoteLimits,
} from "./client";

const QUOTE = {
  pair: "EURUSD",
  bid: 1.0694,
  ask: 1.0696,
  timestamp: new Date("2026-12-24T10:00:00Z"),
};

async function failure(call: Promise<unknown>): Promise<ApiError> {
  const error = await call.then(
    () => undefined,
    (reason: unknown) => reason,
  );
  if (!(error instanceof ApiError)) {
    throw new Error(`Expected an ApiError, got ${String(error)}`);
  }
  return error;
}

describe("getLatestRates", () => {
  it("returns the base, date and rates", async () => {
    const fetch = respondWith(200, saved("latest-eur"));

    const latest = await getLatestRates("EUR");

    expect(fetch.mock.calls[0]?.[0]).toBe("/api/v1/rates/latest?base=EUR");
    expect(latest.base).toBe("EUR");
    expect(latest.date).toBe("2026-12-24");
    expect(Object.keys(latest.rates)).toHaveLength(29);
    expect(latest.rates.USD).toBe(1.0695);
  });

  it("keeps very small rates", async () => {
    respondWith(200, saved("latest-idr"));

    expect((await getLatestRates("IDR")).rates.GBP).toBe(0.000042475);
  });

  it("encodes the base in the address", async () => {
    const fetch = respondWith(200, saved("latest-eur"));

    await getLatestRates("E&R");

    expect(fetch.mock.calls[0]?.[0]).toBe("/api/v1/rates/latest?base=E%26R");
  });

  it.each([
    ["latest-unknown-base", "must be an ISO 4217 currency code"],
    ["latest-blank-base", "must not be blank"],
  ])("reports the field error in %s", async (name, message) => {
    respondWith(400, saved(name));

    const error = await failure(getLatestRates("QQQ"));

    expect(error.kind).toBe("rejected");
    expect(error.message).toBe("The request is not valid");
    expect(error.fieldErrors).toEqual([{ field: "base", message }]);
  });

  it("reports that rates are unavailable on a 502", async () => {
    respondWith(502, saved("latest-aed"));

    const error = await failure(getLatestRates("AED"));

    expect(error.kind).toBe("unavailable");
    expect(error.message).toBe("Reference rates are unavailable");
    expect(error.fieldErrors).toEqual([]);
  });
});

describe("getDailyRates", () => {
  it("returns both dates, the base and the rates", async () => {
    const fetch = respondWith(200, saved("daily-sunday"));

    const daily = await getDailyRates("2026-12-20", "EUR");

    expect(fetch.mock.calls[0]?.[0]).toBe("/api/v1/rates/daily?date=2026-12-20&base=EUR");
    expect(daily.requestedDate).toBe("2026-12-20");
    expect(daily.date).toBe("2026-12-18");
    expect(daily.base).toBe("EUR");
    expect(daily.rates.USD).toBe(1.0704);
  });

  it("reports a base without a rate that day", async () => {
    respondWith(400, saved("daily-no-rate"));

    const error = await failure(getDailyRates("2026-12-18", "CYP"));

    expect(error.kind).toBe("rejected");
    expect(error.message).toBe("No reference rate for CYP on 2026-12-18");
  });

  it("reports the field error for an unknown base", async () => {
    respondWith(400, saved("daily-unknown-base"));

    const error = await failure(getDailyRates("2026-12-18", "QQQ"));

    expect(error.fieldErrors).toEqual([
      { field: "base", message: "must be an ISO 4217 currency code" },
    ]);
  });
});

it("getQuoteLimits returns the limits of a pair", async () => {
  const fetch = respondWith(200, saved("limits-eurusd"));

  const limits = await getQuoteLimits("EURUSD");

  expect(fetch.mock.calls[0]?.[0]).toBe("/api/v1/quotes/limits?pair=EURUSD");
  expect(limits).toEqual({
    pair: "EURUSD",
    maxSpreadBps: 20,
    maxDeviationBps: 100,
    maxQuoteAgeSeconds: 300,
    maxReferenceAgeDays: 4,
  });
});

it("getQuoteLimits reports a pair of one currency", async () => {
  respondWith(400, saved("limits-same-currency"));

  const error = await failure(getQuoteLimits("EUREUR"));

  expect(error.kind).toBe("rejected");
  expect(error.fieldErrors).toEqual([
    { field: "pair", message: "Currencies in a pair must differ" },
  ]);
});

it.each([-1, 0.5])("getQuoteLimits does not accept a limit of %d", async (maxSpreadBps) => {
  const limits = { ...JSON.parse(saved("limits-eurusd")), maxSpreadBps };
  respondWith(200, JSON.stringify(limits));

  expect((await failure(getQuoteLimits("EURUSD"))).kind).toBe("unexpected");
});

it("names its errors, so that they can be told apart in a log", () => {
  expect(new ApiError("rejected", "Why").name).toBe("ApiError");
});

describe("getCrossRate", () => {
  it("returns the rate and its date", async () => {
    const fetch = respondWith(200, saved("cross-gbp-jpy"));

    const cross = await getCrossRate("GBP", "JPY");

    expect(fetch.mock.calls[0]?.[0]).toBe("/api/v1/rates/cross?from=GBP&to=JPY");
    expect(cross).toEqual({
      base: "EUR",
      from: "GBP",
      to: "JPY",
      rate: 206.896964,
      date: "2026-12-24",
    });
  });

  it("reports every field error", async () => {
    respondWith(400, saved("cross-two-errors"));

    expect((await failure(getCrossRate("QQQ", ""))).fieldErrors).toEqual([
      { field: "from", message: "must be an ISO 4217 currency code" },
      { field: "to", message: "must not be blank" },
    ]);
  });

  it("reports a pair of the same currency", async () => {
    respondWith(400, saved("cross-same"));

    expect((await failure(getCrossRate("GBP", "GBP"))).fieldErrors).toEqual([
      { field: "to", message: "Currencies must differ" },
    ]);
  });

  it("passes on the reason when a currency has no reference rate", async () => {
    respondWith(400, saved("cross-no-rate"));

    const error = await failure(getCrossRate("GBP", "AED"));

    expect(error.kind).toBe("rejected");
    expect(error.message).toBe("No reference rate for AED");
    expect(error.fieldErrors).toEqual([]);
  });
});

describe("checkQuote", () => {
  it("posts the quote as JSON with a UTC timestamp", async () => {
    const fetch = respondWith(200, saved("check-pass"));

    await checkQuote(QUOTE);

    const [url, init] = fetch.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/quotes/check");
    expect(init?.method).toBe("POST");
    expect(new Headers(init?.headers).get("content-type")).toBe("application/json");
    expect(JSON.parse(String(init?.body))).toEqual({
      pair: "EURUSD",
      bid: 1.0694,
      ask: 1.0696,
      timestamp: "2026-12-24T10:00:00.000Z",
    });
  });

  it("returns a pass with its figures", async () => {
    respondWith(200, saved("check-pass"));

    const result = await checkQuote(QUOTE);

    expect(result.status).toBe("PASS");
    expect(result.findings).toEqual([]);
    expect(result.mid).toBe(1.0695);
    expect(result.referenceRate).toBe(1.0695);
    expect(result.spreadBps).toBe(1.870032725572698);
    expect(result.deviationBps).toBe(0);
  });

  it("returns a warning", async () => {
    respondWith(200, saved("check-warn"));

    const result = await checkQuote(QUOTE);

    expect(result.status).toBe("WARN");
    expect(result.findings.map((finding) => finding.code)).toEqual(["STALE_QUOTE"]);
  });

  it("returns every finding of a failure in order", async () => {
    respondWith(200, saved("check-fail"));

    const result = await checkQuote(QUOTE);

    expect(result.status).toBe("FAIL");
    expect(result.findings.map(({ code, severity }) => [code, severity])).toEqual([
      ["SPREAD_TOO_WIDE", "WARN"],
      ["DEVIATION_TOO_LARGE", "FAIL"],
      ["FUTURE_QUOTE", "FAIL"],
    ]);
  });

  it("keeps the figures null when a price is not positive", async () => {
    respondWith(200, saved("check-non-positive"));

    expect(await checkQuote({ ...QUOTE, bid: 0 })).toMatchObject({
      status: "FAIL",
      mid: null,
      referenceRate: null,
      spreadBps: null,
      deviationBps: null,
    });
  });

  it("returns the negative spread of a crossed quote", async () => {
    respondWith(200, saved("check-crossed"));

    const result = await checkQuote({ ...QUOTE, bid: 1.0696, ask: 1.0694 });

    expect(result.findings.map((finding) => finding.code)).toEqual(["CROSSED_OR_LOCKED"]);
    expect(result.spreadBps).toBe(-1.870032725572698);
  });

  it("returns the finding for an old reference rate", async () => {
    respondWith(200, saved("check-stale-reference"));

    const result = await checkQuote(QUOTE);

    expect(result.status).toBe("WARN");
    expect(result.findings.map((finding) => finding.code)).toEqual(["STALE_REFERENCE"]);
  });

  it.each([
    "NON_POSITIVE_PRICE",
    "CROSSED_OR_LOCKED",
    "SPREAD_TOO_WIDE",
    "DEVIATION_TOO_LARGE",
    "STALE_QUOTE",
    "FUTURE_QUOTE",
    "STALE_REFERENCE",
  ])("knows the finding %s", async (code) => {
    const finding = { code, severity: "FAIL", message: "Why" };
    respondWith(200, JSON.stringify({ ...JSON.parse(saved("check-pass")), findings: [finding] }));

    expect((await checkQuote(QUOTE)).findings).toEqual([finding]);
  });

  it("reports every invalid field", async () => {
    respondWith(400, saved("check-invalid"));

    const { fieldErrors } = await failure(checkQuote(QUOTE));

    expect(fieldErrors.map((error) => error.field).sort()).toEqual([
      "ask",
      "bid",
      "pair",
      "timestamp",
    ]);
  });

  it.each([
    ["check-no-rate", "No reference rate for AED"],
    ["check-unreadable", "The request body could not be read"],
  ])("passes on the reason in %s", async (name, message) => {
    respondWith(400, saved(name));

    const error = await failure(checkQuote(QUOTE));

    expect(error.kind).toBe("rejected");
    expect(error.message).toBe(message);
  });
});

describe("a response the API should not send", () => {
  it.each([
    ["another shape", 200, '{"base":"EUR"}'],
    ["a rate that is not a number", 200, '{"base":"EUR","date":"2026-12-24","rates":{"USD":"1"}}'],
    ["a rate of zero", 200, '{"base":"EUR","date":"2026-12-24","rates":{"USD":0}}'],
    ["a date that is not a date", 200, '{"base":"EUR","date":"today","rates":{"USD":1}}'],
    ["a body that is not JSON", 200, "<html>"],
    ["a proxy error page", 504, "<html>"],
    ["a 502 that is not a problem detail", 502, "<html>"],
    [
      "a server error",
      500,
      '{"title":"Internal Server Error","status":500,"detail":"The request could not be completed"}',
    ],
  ])("is unexpected: %s", async (_name, status, body) => {
    respondWith(status, body);

    const error = await failure(getLatestRates("EUR"));

    expect(error.kind).toBe("unexpected");
    expect(error.message).toBe("The service gave an unexpected answer");
    expect(error.fieldErrors).toEqual([]);
  });
});

describe("a call that gets no response", () => {
  it("is unreachable when the connection fails", async () => {
    vi.stubGlobal("fetch", async () => {
      throw new TypeError("Failed to fetch");
    });

    const error = await failure(getLatestRates("EUR"));

    expect(error.kind).toBe("unreachable");
    expect(error.message).toBe("The service could not be reached");
  });

  it("is unreachable when the time limit passes", async () => {
    const timeout = vi
      .spyOn(AbortSignal, "timeout")
      .mockReturnValue(AbortSignal.abort(new DOMException("Timed out", "TimeoutError")));
    vi.stubGlobal("fetch", async (_url: string, init: RequestInit) => {
      init.signal?.throwIfAborted();
    });

    const error = await failure(getLatestRates("EUR"));

    expect(timeout).toHaveBeenCalledWith(10_000);
    expect(error.kind).toBe("unreachable");
    timeout.mockRestore();
  });

  it("is unreachable when the response breaks off part way", async () => {
    const broken = new ReadableStream({
      start(controller) {
        controller.enqueue(new TextEncoder().encode('{"base":'));
        controller.error(new TypeError("terminated"));
      },
    });
    vi.stubGlobal("fetch", async () => new Response(broken));

    expect((await failure(getLatestRates("EUR"))).kind).toBe("unreachable");
  });

  it("passes on a cancellation by the caller, which is not an error to show", async () => {
    const reason = new DOMException("Cancelled", "AbortError");
    vi.stubGlobal("fetch", async (_url: string, init: RequestInit) => {
      init.signal?.throwIfAborted();
    });

    await expect(getLatestRates("EUR", AbortSignal.abort(reason))).rejects.toBe(reason);
    await expect(getCrossRate("GBP", "JPY", AbortSignal.abort(reason))).rejects.toBe(reason);
    await expect(getQuoteLimits("EURUSD", AbortSignal.abort(reason))).rejects.toBe(reason);
    await expect(getDailyRates("2026-12-18", "EUR", AbortSignal.abort(reason))).rejects.toBe(
      reason,
    );
  });

  it("stops a call that is already under way when the caller cancels", async () => {
    vi.stubGlobal(
      "fetch",
      (_url: string, init: RequestInit) =>
        new Promise((_resolve, reject) => {
          init.signal?.addEventListener("abort", () => reject(init.signal?.reason));
        }),
    );
    const controller = new AbortController();
    const reason = new DOMException("Cancelled", "AbortError");

    const call = getLatestRates("EUR", controller.signal);
    controller.abort(reason);

    await expect(call).rejects.toBe(reason);
  });
});
