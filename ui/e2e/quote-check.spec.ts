import { expect, type Page, test } from "@playwright/test";
import { expectUsablePage } from "./layout";

async function checkPrices(page: Page, bid: string, ask: string) {
  await page.getByLabel("Bid").fill(bid);
  await page.getByLabel("Ask").fill(ask);
  await page.getByRole("button", { name: "Check quote" }).click();
}

/** They start folded on a phone. */
async function openLatestRates(page: Page) {
  const latest = page.getByRole("region", { name: "Latest rates" });
  if (!(await latest.getByLabel("Find a currency").isVisible())) {
    await latest.getByRole("heading", { name: "Latest rates" }).click();
  }
  return latest;
}

test.beforeEach(async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("1 EUR = 1.0695 USD")).toBeVisible();
});

test("the empty form is usable", async ({ page }) => {
  await expectUsablePage(page);
});

test("a good quote passes, and the result is brought into view", async ({ page }) => {
  await checkPrices(page, "1.0694", "1.0696");

  await expect(page.getByRole("heading", { name: "PASS" })).toBeInViewport();
  await expect(page.getByText("1.87 basis points")).toBeInViewport();
  await expectUsablePage(page);
});

test("a wide quote far from the reference fails with both reasons", async ({ page }) => {
  await checkPrices(page, "1.2", "1.21");

  await expect(page.getByRole("heading", { name: "FAIL" })).toBeInViewport();
  await expect(page.getByRole("list", { name: "Findings" }).getByRole("listitem")).toHaveText([
    /WARN.*Spread is wider/,
    /FAIL.*Mid deviates/,
  ]);
  await expect(page.getByText("Spread is wider")).toBeInViewport({ ratio: 1 });
  await expect(page.getByText("Mid deviates")).toBeInViewport({ ratio: 1 });
  await expectUsablePage(page);
});

test("a result is marked once the form no longer matches it", async ({ page }) => {
  await checkPrices(page, "1.0694", "1.0696");
  await expect(page.getByRole("heading", { name: "PASS" })).toBeVisible();

  await page.getByLabel("Bid").fill("1.2");

  await expect(page.getByText("The form has changed since this check")).toBeVisible();
  await expectUsablePage(page);
});

test("the rate, the prices and the button fit on one phone screen", async ({ page }) => {
  await page.setViewportSize({ width: 412, height: 839 });

  await expect(page.getByText("1 EUR = 1.0695 USD")).toBeInViewport({ ratio: 1 });
  await expect(page.getByLabel("Bid")).toBeInViewport({ ratio: 1 });
  await expect(page.getByRole("button", { name: "Check quote" })).toBeInViewport({ ratio: 1 });
});

test("an old quote is a warning", async ({ page }) => {
  await page.getByLabel("Set time").check();
  await page.getByLabel("Date", { exact: true }).fill("2026-01-05");
  await page.getByLabel("Time", { exact: true }).fill("09:30");
  await expect(page.getByText(/^\d+ days ago, /)).toBeVisible();
  await expectUsablePage(page);
  await checkPrices(page, "1.0694", "1.0696");

  await expect(page.getByRole("heading", { name: "WARN" })).toBeInViewport();
  await expect(page.getByText("Quote is older than the configured maximum age")).toBeVisible();
});

test("a low-value pair can be swapped and checked", async ({ page }) => {
  await page.getByLabel("Quote currency").selectOption("IDR");
  await expect(page.getByText("1 EUR = 19,709.66 IDR")).toBeVisible();
  await page.getByRole("button", { name: "Swap currencies" }).click();
  await expect(page.getByText("1 IDR = 0.000051 EUR")).toBeVisible();

  await checkPrices(page, "0.00005073", "0.00005075");

  await expect(page.getByRole("heading", { name: "PASS" })).toBeInViewport();
  await expect(page.getByText("0.000050736542")).toBeVisible();
  await expectUsablePage(page);
});

test("missing prices are marked, and the first takes the focus", async ({ page }) => {
  await page.getByRole("button", { name: "Check quote" }).click();

  await expect(page.getByLabel("Bid")).toBeFocused();
  await expect(page.getByText("Enter a price")).toHaveCount(2);
  await expectUsablePage(page);
});

test("a service that is down keeps the form, and a retry works", async ({ page }) => {
  await page.route("**/quotes/check", (route) => route.abort(), { times: 1 });
  await checkPrices(page, "1.0694", "1.0696");

  await expect(page.getByRole("alert")).toContainText("The service could not be reached");
  await expectUsablePage(page);
  await page.getByRole("button", { name: "Try again" }).click();

  await expect(page.getByRole("heading", { name: "PASS" })).toBeInViewport();
});

test("a check can be made with the keyboard alone", async ({ page }) => {
  await page.getByLabel("Bid").focus();
  await page.keyboard.type("1.0694");
  await page.keyboard.press("Tab");
  await page.keyboard.type("1.0696");
  await page.keyboard.press("Enter");

  await expect(page.getByRole("heading", { name: "PASS" })).toBeFocused();
});

test("a pair chosen from the latest rates can be checked", async ({ page }) => {
  const latest = await openLatestRates(page);
  await latest.getByLabel("Rates for 1 unit of").selectOption("IDR");
  await expect(latest.getByRole("columnheader", { name: "Rate for 1 IDR" })).toBeVisible();
  await expectUsablePage(page);

  await latest.getByLabel("Find a currency").fill("pound");
  await latest.getByRole("button", { name: "Use IDR/GBP" }).click();

  await expect(page.getByLabel("Bid")).toBeFocused();
  await expect(page.getByLabel("Bid")).toBeInViewport();
  await checkPrices(page, "0.00004247", "0.00004248");
  await expect(page.getByRole("heading", { name: "PASS" })).toBeInViewport();
});

test("a search without a match says so", async ({ page }) => {
  await openLatestRates(page);
  await page
    .getByLabel("Find a currency")
    .fill("a name that is much too long for a narrow phone screen");

  await expect(page.getByText(/^No currency matches/)).toBeVisible();
  await expectUsablePage(page);
});

test("the browser asks whether the page has changed", async ({ page }) => {
  const response = await page.request.get("/");

  expect(response.headers()["cache-control"]).toBe("no-cache");
});

test("each figure is shown against the limit of its pair", async ({ page }) => {
  await checkPrices(page, "1.0690", "1.0700");
  await expect(page.getByText("46% of the limit of 20")).toBeVisible();

  // The service is started with a limit of its own for this pair.
  await page.getByLabel("Base currency").selectOption("GBP");
  await checkPrices(page, "1.2750", "1.2800");
  await expect(page.getByText("78% of the limit of 50")).toBeVisible();
  await expect(page.getByText("Limits on age: 5 minutes for the quote")).toBeVisible();
  await expectUsablePage(page);
});
