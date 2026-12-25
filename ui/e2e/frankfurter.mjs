// Stands in for Frankfurter in the browser tests, so they need no outside network and the rates do
// not change. It answers like the real service: https://frankfurter.dev/v1/
import { createServer } from "node:http";

const EUR_RATES = {
  AUD: 1.6412,
  BRL: 6.0418,
  CAD: 1.5362,
  CHF: 0.9249,
  CNY: 7.1433,
  GBP: 0.83718,
  IDR: 19709.66,
  INR: 99.3505,
  JPY: 173.21,
  NOK: 10.664,
  SEK: 11.238,
  USD: 1.0695,
  ZAR: 18.9841,
};

// Replaced by the euro on 1 January 2008.
const CYPRUS_POUND = 0.585274;
const DAY_MS = 24 * 60 * 60 * 1000;

const isoDay = (date) => date.toISOString().slice(0, 10);

/** The last weekday up to the asked one. Undefined before the first rates. Ignores holidays. */
function published(asked) {
  const date = new Date(Math.min(Date.parse(asked), Date.now()));
  while (date.getUTCDay() % 6 === 0) {
    date.setTime(date.getTime() - DAY_MS);
  }
  return isoDay(date) < "1999-01-04" ? undefined : isoDay(date);
}

function rebased(base, date) {
  const all = { EUR: 1, ...EUR_RATES, ...(date < "2008-01-01" ? { CYP: CYPRUS_POUND } : {}) };
  const divisor = all[base];
  if (divisor === undefined) {
    return undefined;
  }
  return Object.fromEntries(
    Object.entries(all)
      .filter(([code]) => code !== base)
      .map(([code, rate]) => [
        code,
        base === "EUR" ? rate : Number((rate / divisor).toPrecision(5)),
      ]),
  );
}

/** The latest rates are always from today, also at a weekend, so that they are never stale. */
function answer(day, base) {
  const date = day === "latest" ? isoDay(new Date()) : published(day);
  const rates = date && rebased(base, date);
  return rates && { amount: 1, base, date, rates };
}

createServer((request, response) => {
  const url = new URL(request.url, "http://localhost");
  const day = /^\/v1\/(latest|\d{4}-\d{2}-\d{2})$/.exec(url.pathname)?.[1];
  const found = day && answer(day, url.searchParams.get("from") ?? "EUR");
  response.writeHead(found ? 200 : 404, { "content-type": "application/json" });
  response.end(JSON.stringify(found || { message: "not found" }));
}).listen(Number(process.env.PORT));
