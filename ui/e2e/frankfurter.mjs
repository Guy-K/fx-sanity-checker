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

function rebased(base) {
  const all = { EUR: 1, ...EUR_RATES };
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

createServer((request, response) => {
  const url = new URL(request.url, "http://localhost");
  const rates = rebased(url.searchParams.get("from") ?? "EUR");
  const found = url.pathname === "/v1/latest" && rates !== undefined;
  response.writeHead(found ? 200 : 404, { "content-type": "application/json" });
  response.end(
    JSON.stringify(
      found
        ? {
            amount: 1,
            base: url.searchParams.get("from") ?? "EUR",
            // Today, so that the reference is never stale.
            date: new Date().toISOString().slice(0, 10),
            rates,
          }
        : { message: "not found" },
    ),
  );
}).listen(Number(process.env.PORT));
