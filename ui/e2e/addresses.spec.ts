import { expect, test } from "@playwright/test";
import { expectUsablePage } from "./layout";

test("a mistyped address shows a page that leads back", async ({ page }) => {
  const response = await page.goto("/rate");

  expect(response?.status()).toBe(404);
  await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  await expectUsablePage(page);
  await page.getByRole("main").getByRole("link", { name: "Check a quote" }).click();

  await expect(page.getByLabel("Bid")).toBeVisible();
});

test("a slash at the end still opens the rates of that day", async ({ page }) => {
  await page.goto("/rates/?date=2026-12-18&base=GBP");

  await expect(page).toHaveURL("/rates?date=2026-12-18&base=GBP");
  await expect(page.getByRole("button", { name: "Rate for 1 GBP" })).toBeVisible();
});

test("an unknown service address answers in JSON", async ({ page }) => {
  const response = await page.goto("/api/v1/missing");

  expect(response?.status()).toBe(404);
  expect(response?.headers()["content-type"]).toBe("application/problem+json");
});
