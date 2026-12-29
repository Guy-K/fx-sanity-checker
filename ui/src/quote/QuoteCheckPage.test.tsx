import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { type Answer, fakeApi } from "../../test/fakeApi";
import { renderApp } from "../../test/renderApp";
import { saved } from "../../test/respond";
import { stubPhone, stubScreen } from "../../test/screenSize";

const LATEST: Record<string, Answer> = { "GET /rates/latest?base=EUR": [200, saved("latest-eur")] };
const RATES: Record<string, Answer> = {
  ...LATEST,
  "GET /rates/cross?from=EUR&to=USD": [200, saved("cross-eur-usd")],
  "GET /quotes/limits?pair=EURUSD": [200, saved("limits-eurusd")],
};
const DOWN: Answer = [502, saved("latest-aed")];

const OUTDATED = "The form has changed since this check. Check the quote again.";

type User = ReturnType<typeof renderApp>;

async function fillPrices(user: User, bid = "1.0694", ask = "1.0696") {
  await user.type(await screen.findByLabelText("Bid"), bid);
  await user.type(screen.getByLabelText("Ask"), ask);
}

async function check(user: User) {
  await user.click(screen.getByRole("button", { name: "Check quote" }));
}

function sentQuote(fetch: ReturnType<typeof fakeApi>) {
  const call = fetch.mock.calls.findLast(([, init]) => init?.method === "POST");
  return JSON.parse(String(call?.[1]?.body));
}

function posts(fetch: ReturnType<typeof fakeApi>) {
  return fetch.mock.calls.filter(([, init]) => init?.method === "POST").length;
}

function figure(name: string) {
  return screen.getByText(name, { selector: "dt" }).nextElementSibling;
}

afterEach(() => {
  vi.useRealTimers();
});

describe("the currencies", () => {
  it("offers the euro and every published currency, by code and name", async () => {
    fakeApi(RATES);
    renderApp();

    const options = within(await screen.findByLabelText("Base currency")).getAllByRole("option");

    expect(options).toHaveLength(30);
    expect(options.map((option) => option.textContent).slice(0, 2)).toEqual([
      "AUD – Australian Dollar",
      "BRL – Brazilian Real",
    ]);
    expect(options.map((option) => option.textContent)).toContain("EUR – Euro");
  });

  it("starts with EUR/USD", async () => {
    fakeApi(RATES);
    renderApp();

    expect(await screen.findByLabelText("Base currency")).toHaveValue("EUR");
    expect(screen.getByLabelText("Quote currency")).toHaveValue("USD");
  });

  it("says when they cannot be loaded, and loads them on a retry", async () => {
    // The first load is tried twice.
    fakeApi({ ...RATES, "GET /rates/latest?base=EUR": [DOWN, DOWN, [200, saved("latest-eur")]] });
    const user = renderApp();

    expect(await screen.findByRole("alert")).toHaveTextContent("Reference rates are unavailable");
    expect(screen.queryByLabelText("Bid")).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByLabelText("Bid")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});

describe("the prices", () => {
  it("say which currency they are in, also after a swap", async () => {
    fakeApi({ ...RATES, "GET /rates/cross?from=USD&to=EUR": [502, ""] });
    const user = renderApp();

    expect(await screen.findByRole("group", { name: "Prices in USD for 1 EUR" })).toContainElement(
      screen.getByLabelText("Bid"),
    );
    await user.click(screen.getByRole("button", { name: "Swap currencies" }));

    expect(screen.getByRole("group", { name: "Prices in EUR for 1 USD" })).toBeInTheDocument();
  });
});

describe("the reference rate", () => {
  it("shows the rate and its date for the pair", async () => {
    fakeApi(RATES);
    renderApp();

    const reference = await screen.findByRole("region", { name: "Reference rate" });

    expect(await within(reference).findByText("1 EUR = 1.0695 USD")).toBeInTheDocument();
    expect(reference).toHaveTextContent("European Central Bank, 24 December 2026");
    expect(reference).not.toHaveTextContent("Rounded");
  });

  it("follows the pair when the currencies are swapped", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/cross?from=USD&to=EUR": [
        200,
        '{"base":"EUR","from":"USD","to":"EUR","rate":0.935016,"date":"2026-12-24"}',
      ],
    });
    const user = renderApp();

    await user.click(await screen.findByRole("button", { name: "Swap currencies" }));

    expect(await screen.findByText("1 USD = 0.935016 EUR")).toBeInTheDocument();
    expect(screen.getByLabelText("Base currency")).toHaveValue("USD");
    expect(screen.getByLabelText("Quote currency")).toHaveValue("EUR");
  });

  it("says that a very small rate is rounded", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/cross?from=IDR&to=USD": [
        200,
        '{"base":"EUR","from":"IDR","to":"USD","rate":0.000054,"date":"2026-12-24"}',
      ],
    });
    const user = renderApp();

    await user.selectOptions(await screen.findByLabelText("Base currency"), "IDR");

    expect(await screen.findByText("1 IDR = 0.000054 USD")).toBeInTheDocument();
    expect(screen.getByText(/Rounded to 6 decimal places. The check uses more/)).toBeVisible();
  });

  it("asks for two currencies instead of looking up one", async () => {
    const fetch = fakeApi(RATES);
    const user = renderApp();

    await user.selectOptions(await screen.findByLabelText("Quote currency"), "EUR");

    expect(screen.getByRole("region", { name: "Reference rate" })).toHaveTextContent(
      "Choose two different currencies",
    );
    expect(fetch.mock.calls.map(([url]) => url)).not.toContain(
      "/api/v1/rates/cross?from=EUR&to=EUR",
    );
  });

  it("can be loaded again after a failure, and the form still works", async () => {
    fakeApi({
      ...LATEST,
      "GET /rates/cross?from=EUR&to=USD": [DOWN, DOWN, [200, saved("cross-eur-usd")]],
    });
    const user = renderApp();

    const reference = await screen.findByRole("region", { name: "Reference rate" });
    await user.click(await within(reference).findByRole("button", { name: "Try again" }));

    expect(await within(reference).findByText("1 EUR = 1.0695 USD")).toBeInTheDocument();
    expect(screen.getByLabelText("Bid")).toBeEnabled();
  });
});

describe("a check", () => {
  it("sends the quote with the time at which the button was pressed", async () => {
    const fetch = fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);
    const before = Date.now();

    await check(user);
    await screen.findByRole("heading", { name: /PASS/ });

    const { timestamp, ...quote } = sentQuote(fetch);
    expect(quote).toEqual({ pair: "EURUSD", bid: 1.0694, ask: 1.0696 });
    expect(Date.parse(timestamp)).toBeGreaterThanOrEqual(before);
    expect(Date.parse(timestamp)).toBeLessThanOrEqual(Date.now());
  });

  it("sends the time the user entered", async () => {
    const fetch = fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-warn")] });
    const user = renderApp();
    await fillPrices(user);

    await user.click(screen.getByLabelText("Set time"));
    expect(screen.getByLabelText("Date")).not.toHaveValue("");
    expect(screen.getByLabelText("Time")).not.toHaveValue("");
    expect(screen.getByText(/^less than a minute ago, /)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText("Date"), { target: { value: "2026-12-24" } });
    fireEvent.change(screen.getByLabelText("Time"), { target: { value: "09:30" } });
    await check(user);
    await screen.findByRole("heading", { name: /WARN/ });

    expect(sentQuote(fetch).timestamp).toBe(new Date(2026, 11, 24, 9, 30).toISOString());
  });

  it("goes back to the current time", async () => {
    const fetch = fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);
    await user.click(screen.getByLabelText("Set time"));
    await user.clear(screen.getByLabelText("Date"));

    await user.click(screen.getByLabelText("Now"));
    expect(screen.queryByLabelText("Date")).not.toBeInTheDocument();
    await check(user);
    await screen.findByRole("heading", { name: /PASS/ });

    expect(Date.now() - Date.parse(sentQuote(fetch).timestamp)).toBeLessThan(60_000);
  });

  it("shows a pass with its figures, and moves to it", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    const heading = await screen.findByRole("heading", { name: /PASS/ });
    expect(heading).toHaveFocus();
    expect(screen.getByText("EUR/USD, bid 1.0694, ask 1.0696")).toBeInTheDocument();
    expect(screen.getByText("No problems found.")).toBeInTheDocument();
    expect(figure("Mid")).toHaveTextContent("1.0695");
    expect(figure("Reference rate")).toHaveTextContent("1.0695");
    expect(figure("Spread")).toHaveTextContent("1.87 basis points");
    expect(figure("Deviation")).toHaveTextContent("0 basis points");
  });

  it("shows every finding with its severity", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-fail")] });
    const user = renderApp();
    await fillPrices(user, "1.2", "1.21");

    await check(user);

    await screen.findByRole("heading", { name: /FAIL/ });
    const findings = within(screen.getByRole("list", { name: "Findings" })).getAllByRole(
      "listitem",
    );
    expect(findings.map((finding) => finding.textContent)).toEqual([
      "WARNSpread is wider than the configured limit",
      "FAILMid deviates from the reference rate by more than the configured limit",
      "FAILQuote timestamp is more than 5 seconds ahead of the clock",
    ]);
  });

  it.each([
    ["check-crossed", "FAIL", "FAILAsk must be above the bid"],
    ["check-non-positive", "FAIL", "FAILBid and ask must both be positive"],
    ["check-warn", "WARN", "WARNQuote is older than the configured maximum age"],
    [
      "check-stale-reference",
      "WARN",
      "WARNReference rate is older than the configured maximum age",
    ],
  ])("shows the finding in %s", async (name, status, finding) => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved(name)] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    expect(await screen.findByRole("heading", { name: `Result: ${status}` })).toBeInTheDocument();
    expect(screen.getByRole("list", { name: "Findings" })).toHaveTextContent(finding);
  });

  it("says which figures a price of zero leaves out", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-non-positive")] });
    const user = renderApp();
    await fillPrices(user, "0");

    await check(user);

    await screen.findByRole("heading", { name: /FAIL/ });
    for (const name of ["Mid", "Reference rate", "Spread", "Deviation"]) {
      expect(figure(name)).toHaveTextContent("Not calculated");
    }
  });

  it("shows how much of its limit each figure uses", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    expect(await screen.findByText(/^Limits on age: 5 minutes/)).toBeInTheDocument();
    expect(figure("Spread")).toHaveTextContent("1.87 basis points9% of the limit of 20");
    expect(figure("Deviation")).toHaveTextContent("of the limit of 100");
    expect(figure("Mid")).not.toHaveTextContent("limit");
  });

  it("says when a figure is over its limit", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-fail")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    await screen.findByText(/^Limits on age/);
    expect(figure("Deviation")).toHaveTextContent("Over the limit of 100");
  });

  it("shows a crossed quote as using none of its spread limit", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-crossed")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    await screen.findByText(/^Limits on age/);
    expect(figure("Spread")).toHaveTextContent("-1.87 basis points0% of the limit of 20");
  });

  it("still shows the result when the limits cannot be loaded", async () => {
    fakeApi({
      ...RATES,
      "GET /quotes/limits?pair=EURUSD": [500, ""],
      "POST /quotes/check": [200, saved("check-pass")],
    });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    expect(await screen.findByText("The limits could not be loaded.")).toBeInTheDocument();
    expect(figure("Spread")).toHaveTextContent(/^1\.87 basis points$/);
  });

  it("keeps showing what was checked while the form changes, and says it is outdated", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);
    await check(user);
    await screen.findByRole("heading", { name: /PASS/ });
    expect(screen.queryByText(OUTDATED)).not.toBeInTheDocument();

    await user.type(screen.getByLabelText("Bid"), "9");

    expect(screen.getByText("EUR/USD, bid 1.0694, ask 1.0696")).toBeInTheDocument();
    expect(screen.getByText(OUTDATED)).toBeInTheDocument();
    await check(user);
    await waitFor(() => expect(screen.queryByText(OUTDATED)).not.toBeInTheDocument());
  });

  it("is outdated while the form has another pair, and not once the pair is back", async () => {
    fakeApi({
      ...RATES,
      "GET /rates/cross?from=USD&to=EUR": [502, ""],
      "POST /quotes/check": [200, saved("check-pass")],
    });
    const user = renderApp();
    await fillPrices(user);
    await check(user);
    await screen.findByRole("heading", { name: /PASS/ });

    await user.click(screen.getByRole("button", { name: "Swap currencies" }));
    expect(screen.getByText(OUTDATED)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Swap currencies" }));

    expect(screen.queryByText(OUTDATED)).not.toBeInTheDocument();
  });

  it("is outdated when the time of the quote was changed", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);
    await check(user);
    await screen.findByRole("heading", { name: /PASS/ });

    await user.click(screen.getByLabelText("Set time"));

    expect(screen.getByText(OUTDATED)).toBeInTheDocument();
  });

  it("cannot be sent twice while it is under way", async () => {
    const fetch = fakeApi(RATES);
    const user = renderApp();
    await fillPrices(user);
    fetch.mockImplementation(() => new Promise(() => {}));

    await check(user);
    await user.click(screen.getByRole("button", { name: "Checking…" }));

    expect(posts(fetch)).toBe(1);
  });
});

describe("a quote that cannot be checked", () => {
  it("marks each field, moves to the first and sends nothing", async () => {
    const fetch = fakeApi(RATES);
    const user = renderApp();
    await user.type(await screen.findByLabelText("Ask"), "abc");

    await check(user);

    const bid = screen.getByLabelText("Bid");
    expect(bid).toHaveFocus();
    expect(bid).toBeInvalid();
    expect(bid).toHaveAccessibleDescription("Enter a price");
    expect(screen.getByLabelText("Ask")).toHaveAccessibleDescription(
      "Enter a number, such as 1.0841",
    );
    expect(posts(fetch)).toBe(0);
  });

  it("clears the mark once the field is changed", async () => {
    fakeApi(RATES);
    const user = renderApp();
    await screen.findByLabelText("Bid");
    await check(user);

    await user.type(screen.getByLabelText("Bid"), "1");

    expect(screen.getByLabelText("Bid")).toBeValid();
    expect(screen.getByLabelText("Ask")).toBeInvalid();
    expect(screen.getByLabelText("Bid")).toHaveFocus();
  });

  it("marks the pair when both currencies are the same", async () => {
    fakeApi(RATES);
    const user = renderApp();
    await fillPrices(user);
    await user.selectOptions(screen.getByLabelText("Quote currency"), "EUR");

    await check(user);
    expect(screen.getByLabelText("Quote currency")).toHaveAccessibleDescription(
      "Choose two different currencies",
    );

    await user.selectOptions(screen.getByLabelText("Quote currency"), "USD");
    expect(screen.getByLabelText("Quote currency")).toBeValid();
  });

  it.each(["Date", "Time"])("marks a missing %s", async (part) => {
    const fetch = fakeApi(RATES);
    const user = renderApp();
    await fillPrices(user);
    await user.click(screen.getByLabelText("Set time"));
    await user.clear(screen.getByLabelText(part));
    expect(screen.queryByText(/ago, /)).not.toBeInTheDocument();

    await check(user);

    const field = screen.getByLabelText(part);
    expect(field).toHaveAccessibleDescription("Enter the date and time of the quote");
    expect(field).toHaveFocus();
    expect(posts(fetch)).toBe(0);
  });

  it("keeps the age of the entered time up to date", async () => {
    fakeApi(RATES);
    renderApp();
    await screen.findByLabelText("Bid");
    vi.useFakeTimers({ toFake: ["Date", "setInterval", "clearInterval"] });
    vi.setSystemTime(new Date(2026, 11, 27, 22, 0));

    fireEvent.click(screen.getByLabelText("Set time"));
    expect(screen.getByText(/^less than a minute ago, /)).toBeInTheDocument();
    act(() => vi.advanceTimersByTime(3 * 60_000));

    expect(screen.getByText(/^3 minutes ago, /)).toBeInTheDocument();
  });

  it("shows the field errors the service sends", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [400, saved("check-invalid")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    await waitFor(() =>
      expect(screen.getByLabelText("Ask")).toHaveAccessibleDescription(
        "scale must be between -16 and 16",
      ),
    );
    expect(screen.getByLabelText("Quote currency")).toHaveFocus();
    expect(screen.getByRole("alert")).toHaveTextContent("The request is not valid");
  });

  it("shows the reason when the pair has no reference rate", async () => {
    fakeApi({ ...RATES, "POST /quotes/check": [400, saved("check-no-rate")] });
    const user = renderApp();
    await fillPrices(user);

    await check(user);

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("No reference rate for AED");
    expect(within(alert).queryByRole("button")).not.toBeInTheDocument();
  });

  it("says when the service cannot be reached, and checks again on a retry", async () => {
    const fetch = fakeApi({ ...RATES, "POST /quotes/check": [200, saved("check-pass")] });
    const user = renderApp();
    await fillPrices(user);
    await screen.findByText(/^1 EUR =/);
    fetch.mockRejectedValueOnce(new TypeError("Failed to fetch"));

    await check(user);
    expect(await screen.findByRole("alert")).toHaveTextContent("The service could not be reached");
    await user.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByRole("heading", { name: "Result: PASS" })).toBeInTheDocument();
  });

  it("keeps the form when rates are unavailable, and checks again on a retry", async () => {
    const fetch = fakeApi({
      ...RATES,
      "POST /quotes/check": [DOWN, [200, saved("check-pass")]],
    });
    const user = renderApp();
    await fillPrices(user);

    await check(user);
    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Reference rates are unavailable");
    expect(screen.getByLabelText("Bid")).toHaveValue("1.0694");
    await user.click(within(alert).getByRole("button", { name: "Try again" }));

    expect(await screen.findByRole("heading", { name: /PASS/ })).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(posts(fetch)).toBe(2);
  });
});

describe("on a phone", () => {
  beforeEach(() => stubPhone());

  it("shows the reference rate in the form, above the prices", async () => {
    fakeApi(RATES);
    renderApp();

    const form = (await screen.findByLabelText("Bid")).closest("form");
    const reference = screen.getByRole("region", { name: "Reference rate" });

    expect(await within(reference).findByText("1 EUR = 1.0695 USD")).toBeInTheDocument();
    expect(form).toContainElement(reference);
    expect(reference.compareDocumentPosition(screen.getByLabelText("Bid"))).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
  });

  it("folds the latest rates with the width of the screen, until the user chooses", async () => {
    const screenSize = stubScreen(true);
    fakeApi(RATES);
    const user = renderApp();
    const latest = await screen.findByRole("region", { name: "Latest rates" });
    const fold = within(latest).getByRole("group");

    act(() => screenSize.resize(false));
    expect(fold).toHaveAttribute("open");
    act(() => screenSize.resize(true));
    expect(fold).not.toHaveAttribute("open");
    await user.click(within(latest).getByRole("heading", { name: "Latest rates" }));
    await waitFor(() => expect(fold).toHaveAttribute("open"));
    act(() => screenSize.resize(false));
    act(() => screenSize.resize(true));

    expect(fold).toHaveAttribute("open");
  });

  it("starts with the latest rates folded", async () => {
    fakeApi(RATES);
    const user = renderApp();
    const latest = await screen.findByRole("region", { name: "Latest rates" });
    expect(within(latest).getByRole("group")).not.toHaveAttribute("open");

    await user.click(within(latest).getByRole("heading", { name: "Latest rates" }));

    expect(within(latest).getByRole("group")).toHaveAttribute("open");
  });
});

it("shows the reference rate beside the form on a wide screen, with the latest rates open", async () => {
  fakeApi(RATES);
  renderApp();

  const form = (await screen.findByLabelText("Bid")).closest("form");
  expect(form).not.toContainElement(screen.getByRole("region", { name: "Reference rate" }));
  const latest = screen.getByRole("region", { name: "Latest rates" });
  expect(within(latest).getByRole("group")).toHaveAttribute("open");
});
