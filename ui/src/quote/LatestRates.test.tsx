import { screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { type Answer, fakeApi } from "../../test/fakeApi";
import { renderApp } from "../../test/renderApp";
import { saved } from "../../test/respond";

const RATES: Record<string, Answer> = {
  "GET /rates/latest?base=EUR": [200, saved("latest-eur")],
  "GET /rates/latest?base=IDR": [200, saved("latest-idr")],
  "GET /rates/cross?from=EUR&to=USD": [200, saved("cross-eur-usd")],
};
const DOWN: Answer = [502, saved("latest-aed")];

async function latestRates() {
  return within(await screen.findByRole("region", { name: "Latest rates" }));
}

function rows(region: Awaited<ReturnType<typeof latestRates>>) {
  return region
    .getAllByRole("row")
    .slice(1)
    .map((row) => row.textContent);
}

describe("the latest rates", () => {
  it("lists every rate against the euro, by code", async () => {
    fakeApi(RATES);
    renderApp();
    const region = await latestRates();

    const listed = rows(region);

    expect(listed).toHaveLength(29);
    expect(listed[0]).toMatch(/^AUDAustralian Dollar1\.6412/);
    expect(listed.at(-1)).toMatch(/^ZARSouth African Rand18\.9841/);
    expect(region.getByText(/24 December 2026/)).toBeInTheDocument();
    expect(region.getByRole("columnheader", { name: "Rate for 1 EUR" })).toBeInTheDocument();
  });

  it("lists the rates against another base", async () => {
    fakeApi(RATES);
    const user = renderApp();
    const region = await latestRates();

    await user.selectOptions(region.getByLabelText("Rates for 1 unit of"), "IDR");

    expect(await region.findByRole("columnheader", { name: "Rate for 1 IDR" })).toBeInTheDocument();
    expect(rows(region).find((row) => row?.startsWith("GBP"))).toContain("0.000042475");
  });

  it.each([
    ["gb", ["GBP"]],
    [" dollar ", ["AUD", "CAD", "HKD", "NZD", "SGD", "USD"]],
  ])("finds currencies by code or name: %j", async (text, codes) => {
    fakeApi(RATES);
    const user = renderApp();
    const region = await latestRates();

    await user.type(region.getByLabelText("Find a currency"), text);

    expect(rows(region).map((row) => row?.slice(0, 3))).toEqual(codes);
  });

  it("says how many currencies are listed", async () => {
    fakeApi(RATES);
    const user = renderApp();
    const region = await latestRates();
    expect(region.getByText("29 currencies")).toBeInTheDocument();

    await user.type(region.getByLabelText("Find a currency"), "dollar");

    expect(region.getByText("6 of 29 currencies")).toBeInTheDocument();
  });

  it("says so when no currency matches", async () => {
    fakeApi(RATES);
    const user = renderApp();
    const region = await latestRates();

    await user.type(region.getByLabelText("Find a currency"), "zzz");

    expect(region.getByText("No currency matches “zzz”.")).toBeInTheDocument();
    expect(region.queryByRole("table")).not.toBeInTheDocument();
  });

  it("puts a pair in the form, ready for its prices", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/cross?from=IDR&to=GBP": [
        200,
        '{"base":"EUR","from":"IDR","to":"GBP","rate":0.000042,"date":"2026-12-24"}',
      ],
    });
    const user = renderApp();
    const region = await latestRates();
    await user.selectOptions(region.getByLabelText("Rates for 1 unit of"), "IDR");

    await user.click(await region.findByRole("button", { name: "Use IDR/GBP" }));

    expect(screen.getByLabelText("Base currency")).toHaveValue("IDR");
    expect(screen.getByLabelText("Quote currency")).toHaveValue("GBP");
    expect(screen.getByLabelText("Bid")).toHaveFocus();
  });

  it("can be loaded again after a failure", async () => {
    fakeApi({ ...RATES, "GET /rates/latest?base=IDR": [DOWN, DOWN, [200, saved("latest-idr")]] });
    const user = renderApp();
    const region = await latestRates();
    await user.selectOptions(region.getByLabelText("Rates for 1 unit of"), "IDR");

    expect(await region.findByRole("alert")).toHaveTextContent("Reference rates are unavailable");
    await user.click(region.getByRole("button", { name: "Try again" }));

    expect(await region.findByRole("columnheader", { name: "Rate for 1 IDR" })).toBeInTheDocument();
  });
});
