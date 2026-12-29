import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { type Answer, fakeApi } from "../../test/fakeApi";
import { renderApp } from "../../test/renderApp";
import { saved } from "../../test/respond";
import { downloadText } from "./downloadText";

vi.mock("./downloadText");

const RATES: Record<string, Answer> = {
  "GET /rates/daily?date=2026-12-20&base=EUR": [200, saved("daily-sunday")],
  "GET /rates/daily?date=2026-12-18&base=EUR": [200, saved("daily-friday")],
  "GET /rates/daily?date=2026-12-18&base=IDR": [200, saved("daily-friday-idr")],
  "GET /rates/daily?date=1999-01-04&base=EUR": [200, saved("daily-first-day")],
  "GET /rates/daily?date=2026-12-18&base=CYP": [400, saved("daily-no-rate")],
};
const DOWN: Answer = [502, saved("latest-aed")];

/** The rates of 18 December, as if they were published on another day. */
function ratesOf(date: string, requestedDate = date) {
  return JSON.stringify({ ...JSON.parse(saved("daily-friday")), date, requestedDate });
}

const day = () => screen.getByLabelText("Day");
const press = (name: string) => screen.findByRole("button", { name });

async function codes() {
  const rows = within(await screen.findByRole("table")).getAllByRole("row");
  return rows.slice(1).map((row) => row.textContent?.slice(0, 3));
}

describe("the rates by day page", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-20T09:00:00Z") });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("starts on today, and is reached from the menu", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/latest?base=EUR": [200, saved("latest-eur")],
      "GET /rates/cross?from=EUR&to=USD": [200, saved("cross-eur-usd")],
    });
    const user = renderApp();

    await user.click(screen.getByRole("link", { name: "Rates by day" }));

    expect(await codes()).toHaveLength(29);
    expect(day()).toHaveValue("2026-12-20");
    expect(screen.getByRole("link", { name: "Rates by day" })).toHaveAttribute(
      "aria-current",
      "page",
    );
    expect(document.title).toBe("Rates by day – FX Rate Sanity Checker");
  });

  it("says when the rates are from an earlier day", async () => {
    fakeApi(RATES);
    renderApp("/rates");

    expect(await screen.findByRole("status")).toHaveTextContent(
      "There are no rates for 20 December 2026. These are the last ones before it, from 18 December 2026.",
    );
  });

  it("says nothing about the day when it has its own rates", async () => {
    fakeApi(RATES);
    renderApp("/rates?date=2026-12-18");

    expect(await screen.findByText(/^European Central Bank, 18 December 2026/)).toBeInTheDocument();
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });

  it("opens the day and base in the address", async () => {
    fakeApi(RATES);
    renderApp("/rates?date=2026-12-18&base=IDR");

    expect(await screen.findByRole("columnheader", { name: "Rate for 1 IDR" })).toBeInTheDocument();
    expect(screen.getByLabelText("Rates for 1 unit of")).toHaveValue("IDR");
  });

  it("keeps the base and the search while going to the previous day with rates", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/daily?date=2026-12-17&base=EUR": [200, ratesOf("2026-12-17")],
    });
    const user = renderApp("/rates");
    await user.type(await screen.findByLabelText("Find a currency"), "gbp");

    // Sunday already shows the rates of Friday 18 December.
    await user.click(await press("Previous day"));
    await waitFor(() => expect(day()).toHaveValue("2026-12-17"));
    expect(await codes()).toEqual(["GBP"]);
    await user.click(await press("Next day"));
    await waitFor(() => expect(day()).toHaveValue("2026-12-18"));
    await screen.findByRole("option", { name: /^IDR/ });
    await user.selectOptions(screen.getByLabelText("Rates for 1 unit of"), "IDR");

    expect(window.location.search).toBe("?date=2026-12-18&base=IDR");
    expect(await screen.findByText("0.000042424")).toBeInTheDocument();
    expect(await codes()).toEqual(["GBP"]);
  });

  it("goes forward past a weekend, to the newest rates and no further", async () => {
    vi.setSystemTime("2026-12-22T09:00:00Z");
    fakeApi({
      ...RATES,
      "GET /rates/daily?date=2026-12-21&base=EUR": [200, ratesOf("2026-12-21")],
      "GET /rates/daily?date=2026-12-22&base=EUR": [200, ratesOf("2026-12-21", "2026-12-22")],
    });
    const user = renderApp("/rates?date=2026-12-18");
    await codes();

    await user.click(await press("Next day"));

    await waitFor(() => expect(day()).toHaveValue("2026-12-21"));
    await waitFor(async () =>
      expect(await press("Next day")).toHaveAttribute("aria-disabled", "true"),
    );
  });

  it("does not go forward before the newest rates are known", async () => {
    let finish: (response: Response) => void = () => {};
    const fetch = fakeApi(RATES);
    const answer = fetch.getMockImplementation();
    fetch.mockImplementation((url, init) =>
      String(url).includes("date=2026-12-20")
        ? new Promise((resolve) => (finish = resolve))
        : (answer?.(url, init) ?? Promise.reject()),
    );
    renderApp("/rates?date=2026-12-18");
    await codes();
    expect(await press("Next day")).toHaveAttribute("aria-disabled", "true");

    await act(async () => finish(new Response(saved("daily-sunday"))));

    // Friday 18 December has the newest rates, so there is still nothing to go to.
    expect(await press("Next day")).toHaveAttribute("aria-disabled", "true");
    expect(await press("Previous day")).toHaveAttribute("aria-disabled", "false");
  });

  it("forgets a step when another day is chosen before it is done", async () => {
    const fetch = fakeApi(RATES);
    const user = renderApp("/rates");
    await codes();
    let finish: (response: Response) => void = () => {};
    fetch.mockImplementationOnce(() => new Promise((resolve) => (finish = resolve)));

    await user.click(await press("Previous day"));
    expect(await press("Previous day")).toHaveAttribute("aria-disabled", "true");
    fireEvent.change(day(), { target: { value: "1999-01-04" } });
    finish(new Response(ratesOf("2026-12-17")));

    expect(await screen.findByRole("rowheader", { name: /Greek Drachma/ })).toBeInTheDocument();
    expect(day()).toHaveValue("1999-01-04");
  });

  it("shows why a step failed on the neighbouring day", async () => {
    fakeApi({ ...RATES, "GET /rates/daily?date=2026-12-17&base=EUR": DOWN });
    const user = renderApp("/rates?date=2026-12-18");
    await codes();

    await user.click(await press("Previous day"));

    expect(await screen.findByRole("alert")).toHaveTextContent("Reference rates are unavailable");
    expect(day()).toHaveValue("2026-12-17");
  });

  it("accepts the base in the address in lower case", async () => {
    fakeApi(RATES);
    renderApp("/rates?date=2026-12-18&base=idr");

    expect(await screen.findByRole("columnheader", { name: "Rate for 1 IDR" })).toBeInTheDocument();
  });

  it("does not go past today", async () => {
    const fetch = fakeApi(RATES);
    const user = renderApp("/rates");
    await codes();

    expect(await press("Next day")).toHaveAttribute("aria-disabled", "true");
    await user.click(await press("Next day"));

    expect(day()).toHaveValue("2026-12-20");
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("does not go before the first day, which has currencies that no longer exist", async () => {
    fakeApi(RATES);
    const user = renderApp("/rates?date=1999-01-04");

    expect(await codes()).toContain("GRD");
    expect(screen.getByRole("rowheader", { name: /Greek Drachma/ })).toBeInTheDocument();
    await user.click(await press("Previous day"));

    expect(day()).toHaveValue("1999-01-04");
    expect(await press("Next day")).toHaveAttribute("aria-disabled", "false");
  });

  it.each([
    ["2026-12-21", "Choose today or an earlier day"],
    ["1999-01-03", "The first rates are from 4 January 1999"],
    ["nonsense", "Choose a day"],
  ])("refuses %s in the address without asking the service", async (date, problem) => {
    const fetch = fakeApi(RATES);
    renderApp(`/rates?date=${date}`);

    expect(day()).toHaveAccessibleDescription(problem);
    expect(day()).toBeInvalid();
    expect(screen.queryByRole("table")).not.toBeInTheDocument();
    expect(await press("Next day")).toHaveAttribute("aria-disabled", "true");
    expect(fetch).not.toHaveBeenCalled();
  });

  it("lets the user clear the day and choose another", async () => {
    fakeApi(RATES);
    const user = renderApp("/rates");
    await codes();

    await user.clear(day());
    expect(day()).toHaveAccessibleDescription("Choose a day");
    await user.type(day(), "2026-12-18");

    expect(await screen.findByText(/^European Central Bank, 18 December 2026/)).toBeInTheDocument();
  });

  it("explains a base without a rate that day, and lets the user choose another", async () => {
    fakeApi(RATES);
    const user = renderApp("/rates?date=2026-12-18&base=CYP");

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "No reference rate for CYP on 2026-12-18",
    );
    const base = screen.getByLabelText("Rates for 1 unit of");
    expect(base).toHaveValue("CYP");
    await screen.findByRole("option", { name: /^USD/ });
    await user.selectOptions(base, "EUR");

    expect(await codes()).toHaveLength(29);
  });

  it("marks a base in the address that is not a known currency", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/daily?date=2026-12-18&base=QQQ": [400, saved("daily-unknown-base")],
    });
    renderApp("/rates?date=2026-12-18&base=QQQ");

    const problem = "QQQ is not a currency. Choose one from the list";
    expect(await screen.findByText(problem)).toBeInTheDocument();
    const base = screen.getByLabelText("Rates for 1 unit of");
    expect(base).toHaveAccessibleDescription(problem);
    expect(within(base).getByRole("option", { name: "QQQ" })).toBeInTheDocument();
    // The field already says it.
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("uses the euro when the base in the address is not a currency code", async () => {
    fakeApi(RATES);
    renderApp("/rates?date=2026-12-18&base=%3Cb%3E");

    expect(await screen.findByRole("columnheader", { name: "Rate for 1 EUR" })).toBeInTheDocument();
  });

  it("can be loaded again after a failure", async () => {
    fakeApi({
      "GET /rates/daily?date=2026-12-18&base=EUR": [DOWN, DOWN, [200, saved("daily-friday")]],
    });
    const user = renderApp("/rates?date=2026-12-18");

    expect(await screen.findByRole("alert")).toHaveTextContent("Reference rates are unavailable");
    await user.click(await press("Try again"));

    expect(await codes()).toHaveLength(29);
  });

  it("sorts by rate and turns the order around", async () => {
    fakeApi(RATES);
    const user = renderApp("/rates?date=2026-12-18");
    await codes();
    expect(screen.getByRole("columnheader", { name: "Currency" })).toHaveAttribute(
      "aria-sort",
      "ascending",
    );

    await user.click(await press("Rate for 1 EUR"));
    const ascending = await codes();
    await user.click(await press("Rate for 1 EUR"));

    expect(ascending.slice(0, 2)).toEqual(["GBP", "CHF"]);
    expect(await codes()).toEqual(ascending.toReversed());
    expect(screen.getByRole("columnheader", { name: "Rate for 1 EUR" })).toHaveAttribute(
      "aria-sort",
      "descending",
    );
    expect(screen.getByRole("columnheader", { name: "Currency" })).not.toHaveAttribute("aria-sort");
  });

  it("downloads all rates of the day, also when the table is filtered", async () => {
    fakeApi(RATES);
    const user = renderApp("/rates");
    await user.type(await screen.findByLabelText("Find a currency"), "gbp");

    await user.click(await press("Download CSV"));

    expect(downloadText).toHaveBeenCalledExactlyOnceWith(
      "fx-rates-EUR-2026-12-18.csv",
      expect.stringMatching(/^date,base,currency,name,rate\r\n(2026-12-18,EUR,.*\r\n){29}$/),
    );
  });
});
