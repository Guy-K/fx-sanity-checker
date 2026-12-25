import type { z } from "zod";
import {
  type CrossRate,
  crossRateSchema,
  type DailyRates,
  dailyRatesSchema,
  type FieldError,
  type LatestRates,
  latestRatesSchema,
  problemSchema,
  type QuoteCheckResult,
  type QuoteLimits,
  quoteCheckResultSchema,
  quoteLimitsSchema,
} from "./schemas";

/** Longer than the service's own limits for Frankfurter: 2 s to connect and 5 s to read. */
const TIMEOUT_MS = 10_000;

/**
 * Why a call failed.
 *
 * - `rejected`: the request was not valid. `fieldErrors` says where, when the service does.
 * - `unavailable`: the service has no reference rates at the moment.
 * - `unreachable`: no response arrived in time.
 * - `unexpected`: the response is not one the API describes.
 */
export type ApiErrorKind = "rejected" | "unavailable" | "unreachable" | "unexpected";

/** A failed call, with a message that can be shown to the user. */
export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly fieldErrors: readonly FieldError[];

  constructor(kind: ApiErrorKind, message: string, fieldErrors: readonly FieldError[] = []) {
    super(message);
    this.name = "ApiError";
    this.kind = kind;
    this.fieldErrors = fieldErrors;
  }
}

/**
 * A quote as the user entered it. The prices must be finite and have at most 15 significant digits,
 * because a longer one is rounded before it is sent. The form checks both.
 */
export interface QuoteToCheck {
  pair: string;
  bid: number;
  ask: number;
  timestamp: Date;
}

export function getLatestRates(base: string, signal?: AbortSignal): Promise<LatestRates> {
  return call(`/rates/latest?${new URLSearchParams({ base })}`, latestRatesSchema, { signal });
}

/** The rates that applied on a day, which is an ISO date. */
export function getDailyRates(
  date: string,
  base: string,
  signal?: AbortSignal,
): Promise<DailyRates> {
  return call(`/rates/daily?${new URLSearchParams({ date, base })}`, dailyRatesSchema, { signal });
}

export function getCrossRate(from: string, to: string, signal?: AbortSignal): Promise<CrossRate> {
  return call(`/rates/cross?${new URLSearchParams({ from, to })}`, crossRateSchema, { signal });
}

/** The limits that the service checks a pair against. */
export function getQuoteLimits(pair: string, signal?: AbortSignal): Promise<QuoteLimits> {
  return call(`/quotes/limits?${new URLSearchParams({ pair })}`, quoteLimitsSchema, { signal });
}

export function checkQuote(quote: QuoteToCheck): Promise<QuoteCheckResult> {
  return call("/quotes/check", quoteCheckResultSchema, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(quote),
  });
}

type CallOptions = Omit<RequestInit, "signal"> & { signal?: AbortSignal | undefined };

async function call<T>(
  path: string,
  schema: z.ZodType<T>,
  { signal, ...init }: CallOptions,
): Promise<T> {
  const timeout = AbortSignal.timeout(TIMEOUT_MS);
  let response: Response;
  let text: string;
  try {
    response = await fetch(`/api/v1${path}`, {
      ...init,
      signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    });
    text = await response.text();
  } catch {
    // The caller gave up, so there is nothing to report.
    signal?.throwIfAborted();
    throw new ApiError("unreachable", "The service could not be reached");
  }
  if (!response.ok) {
    throw problem(response.status, text);
  }
  return parse(schema, text);
}

function problem(status: number, text: string): ApiError {
  if (status !== 400 && status !== 502) {
    return unexpected();
  }
  const { detail, errors } = parse(problemSchema, text);
  return new ApiError(status === 400 ? "rejected" : "unavailable", detail, errors);
}

function parse<T>(schema: z.ZodType<T>, text: string): T {
  let json: unknown;
  try {
    json = JSON.parse(text);
  } catch {
    throw unexpected();
  }
  const result = schema.safeParse(json);
  if (!result.success) {
    throw unexpected();
  }
  return result.data;
}

function unexpected(): ApiError {
  return new ApiError("unexpected", "The service gave an unexpected answer");
}
