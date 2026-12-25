import type { QuoteToCheck } from "../api/client";

/** The form as the user filled it in. */
export interface QuoteInput {
  base: string;
  quote: string;
  bid: string;
  ask: string;
  useCurrentTime: boolean;
  /** The value of a `datetime-local` input, in the user's time zone. */
  time: string;
}

/** The names the API uses, so its field errors can be shown in the same places. */
export type QuoteField = "pair" | "bid" | "ask" | "timestamp";

export type QuoteErrors = Partial<Record<QuoteField, string>>;

/** A JavaScript number keeps this many digits of any decimal. */
const MAX_DIGITS = 15;

/** The API's own limit. */
const MAX_DECIMALS = 16;

/** Returns the quote to send, or what the user has to correct. */
export function validateQuote(
  input: QuoteInput,
  now: Date,
): { quote: QuoteToCheck } | { errors: QuoteErrors } {
  const errors: QuoteErrors = {};
  if (input.base === input.quote) {
    errors.pair = "Choose two different currencies";
  }
  const bid = parsePrice(input.bid);
  if (typeof bid === "string") {
    errors.bid = bid;
  }
  const ask = parsePrice(input.ask);
  if (typeof ask === "string") {
    errors.ask = ask;
  }
  const timestamp = input.useCurrentTime ? now : new Date(input.time);
  if (Number.isNaN(timestamp.getTime())) {
    errors.timestamp = "Enter the date and time of the quote";
  }
  if (typeof bid === "string" || typeof ask === "string" || Object.keys(errors).length > 0) {
    return { errors };
  }
  return { quote: { pair: input.base + input.quote, bid, ask, timestamp } };
}

/**
 * Returns the price, or a message when it cannot be read. Zero and negative prices are allowed,
 * because the check itself reports them. A comma is read as a decimal point, which is the only one
 * some phone keypads offer, unless it could also separate thousands.
 */
function parsePrice(input: string): number | string {
  const text = input.trim();
  if (text === "") {
    return "Enter a price";
  }
  if (/^-?[1-9]\d{0,2},\d{3}$/.test(text)) {
    return `Is that ${text.replace(",", ".")} or ${text.replace(",", "")}? Add a zero at the end, or leave out the comma`;
  }
  const match = /^-?(\d*)(?:[.,](\d*))?$/.exec(text);
  const whole = match?.[1] ?? "";
  const decimals = match?.[2] ?? "";
  if (whole + decimals === "") {
    return "Enter a number, such as 1.0841";
  }
  const usedDecimals = decimals.replace(/0+$/, "");
  if (usedDecimals.length > MAX_DECIMALS) {
    return `Use at most ${MAX_DECIMALS} decimal places`;
  }
  if ((whole + usedDecimals).replace(/^0+/, "").length > MAX_DIGITS) {
    return `Use at most ${MAX_DIGITS} digits`;
  }
  return Number(text.replace(",", "."));
}
