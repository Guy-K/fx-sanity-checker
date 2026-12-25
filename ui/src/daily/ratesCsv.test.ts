// @vitest-environment node
import { expect, it } from "vitest";
import { ratesCsv } from "./ratesCsv";

const DAY = { base: "EUR", requestedDate: "2026-12-20", date: "2026-12-18" };

it("has a row for each currency, by code, with the date of publication", () => {
  const { name, text } = ratesCsv({ ...DAY, rates: { USD: 1.0704, ISK: 148.5 } });

  expect(name).toBe("fx-rates-EUR-2026-12-18.csv");
  expect(text).toBe(
    "date,base,currency,name,rate\r\n" +
      "2026-12-18,EUR,ISK,Icelandic Krona,148.5\r\n" +
      "2026-12-18,EUR,USD,US Dollar,1.0704\r\n",
  );
});

it("puts the currencies in order", () => {
  const { text } = ratesCsv({ ...DAY, rates: { GBP: 0.8, USD: 1.07, AUD: 1.6, CHF: 0.9 } });

  expect(text.match(/(?<=EUR,)[A-Z]{3}/g)).toEqual(["AUD", "CHF", "GBP", "USD"]);
});

it("is plain ASCII for every currency the ECB has published", () => {
  const codes =
    "AUD BGN BRL CAD CHF CNY CYP CZK DKK EEK EUR GBP HKD HRK HUF IDR ILS INR ISK JPY KRW LTL LVL " +
    "MTL MXN MYR NOK NZD PHP PLN ROL RON RUB SEK SGD SIT SKK THB TRL TRY USD ZAR";
  const rates = Object.fromEntries(codes.split(" ").map((code) => [code, 1]));

  const { text } = ratesCsv({ ...DAY, rates });

  expect(text).toMatch(/^[\r\n -~]+$/);
  expect(text).toContain(",ISK,Icelandic Krona,1\r\n");
  expect(text).toContain(",ROL,Romanian Leu (1952-2006),1\r\n");
});

it.each([
  [0.000042475, "0.000042475"],
  [4.2e-7, "0.00000042"],
  [1.870032725572698, "1.870032725572698"],
  [19709.66, "19709.66"],
  [1234567.891234, "1234567.891234"],
])("writes %d in full as %s", (rate, written) => {
  const { text } = ratesCsv({ ...DAY, rates: { USD: rate } });

  expect(text).toContain(`,US Dollar,${written}\r\n`);
});
