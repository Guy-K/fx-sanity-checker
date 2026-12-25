import { QueryClient, queryOptions } from "@tanstack/react-query";
import { ApiError, getCrossRate, getDailyRates, getLatestRates, getQuoteLimits } from "./client";

/** Rates change once a working day, and the service keeps its own copy for 15 minutes. */
const STALE_TIME_MS = 5 * 60_000;

export function latestRatesQuery(base: string) {
  return queryOptions({
    queryKey: ["rates", "latest", base],
    queryFn: ({ signal }) => getLatestRates(base, signal),
    staleTime: STALE_TIME_MS,
  });
}

export function dailyRatesQuery(date: string, base: string) {
  return queryOptions({
    queryKey: ["rates", "daily", date, base],
    queryFn: ({ signal }) => getDailyRates(date, base, signal),
    staleTime: STALE_TIME_MS,
  });
}

export function crossRateQuery(from: string, to: string) {
  return queryOptions({
    queryKey: ["rates", "cross", from, to],
    queryFn: ({ signal }) => getCrossRate(from, to, signal),
    staleTime: STALE_TIME_MS,
  });
}

/** The limits change only when the service is restarted with other settings. */
export function quoteLimitsQuery(pair: string) {
  return queryOptions({
    queryKey: ["quotes", "limits", pair],
    queryFn: ({ signal }) => getQuoteLimits(pair, signal),
    staleTime: STALE_TIME_MS,
  });
}

/** Retries once, and only a failure that may have passed by then. */
export function shouldRetry(failureCount: number, error: Error): boolean {
  return (
    failureCount < 1 &&
    error instanceof ApiError &&
    (error.kind === "unavailable" || error.kind === "unreachable")
  );
}

/** `retryDelay` is for tests. Without it, TanStack Query waits a second before the retry. */
export function createQueryClient({ retryDelay }: { retryDelay?: number } = {}): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: shouldRetry, ...(retryDelay === undefined ? {} : { retryDelay }) },
    },
  });
}
