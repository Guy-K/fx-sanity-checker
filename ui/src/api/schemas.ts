import { z } from "zod";

/** A currency amount against its base. The service never sends zero or less. */
const rate = z.number().positive();

export const latestRatesSchema = z.object({
  base: z.string(),
  date: z.iso.date(),
  rates: z.record(z.string(), rate),
});

/** `date` is the day of publication, which is before `requestedDate` when that day had none. */
export const dailyRatesSchema = latestRatesSchema.extend({ requestedDate: z.iso.date() });

export const crossRateSchema = z.object({
  base: z.string(),
  from: z.string(),
  to: z.string(),
  rate,
  date: z.iso.date(),
});

export const quoteCheckResultSchema = z.object({
  status: z.enum(["PASS", "WARN", "FAIL"]),
  findings: z.array(
    z.object({
      code: z.enum([
        "NON_POSITIVE_PRICE",
        "CROSSED_OR_LOCKED",
        "SPREAD_TOO_WIDE",
        "DEVIATION_TOO_LARGE",
        "STALE_QUOTE",
        "FUTURE_QUOTE",
        "STALE_REFERENCE",
      ]),
      severity: z.enum(["WARN", "FAIL"]),
      message: z.string(),
    }),
  ),
  // All four are null when bid or ask is not positive.
  mid: z.number().nullable(),
  referenceRate: z.number().nullable(),
  spreadBps: z.number().nullable(),
  deviationBps: z.number().nullable(),
});

/** The service does not start with a negative limit. */
const limit = z.int().nonnegative();

export const quoteLimitsSchema = z.object({
  pair: z.string(),
  maxSpreadBps: limit,
  maxDeviationBps: limit,
  maxQuoteAgeSeconds: limit,
  maxReferenceAgeDays: limit,
});

/** The parts of an RFC 9457 problem detail that the UI uses. */
export const problemSchema = z.object({
  detail: z.string(),
  errors: z.array(z.object({ field: z.string(), message: z.string() })).default([]),
});

export type LatestRates = z.infer<typeof latestRatesSchema>;
export type DailyRates = z.infer<typeof dailyRatesSchema>;
export type CrossRate = z.infer<typeof crossRateSchema>;
export type QuoteCheckResult = z.infer<typeof quoteCheckResultSchema>;
export type QuoteLimits = z.infer<typeof quoteLimitsSchema>;
export type FieldError = z.infer<typeof problemSchema>["errors"][number];
