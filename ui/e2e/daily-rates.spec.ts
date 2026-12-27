import { readFile } from "node:fs/promises";
import { expect, test } from "@playwright/test";
import { expectUsablePage } from "./layout";

test("today's rates are one tap away from the first page", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("link", { name: "Rates by day" }).click();

  await expect(page.getByRole("rowheader", { name: /USD/ })).toBeVisible();
  await expect(page.getByLabel("Day", { exact: true })).toHaveValue(
    new Date().toISOString().slice(0, 10),
  );
  await expect(page).toHaveTitle("Rates by day – FX Rate Sanity Checker");
  await expectUsablePage(page);
});

test("a Sunday shows Friday's rates and says so", async ({ page }) => {
  await page.goto("/rates?date=2026-12-20");

  await expect(page.getByRole("status")).toContainText("from 18 December 2026");
  await expect(page.getByRole("rowheader")).toHaveCount(13);
  await expectUsablePage(page);
});

test("the day and base can be changed, and stay after a reload", async ({ page }) => {
  await page.goto("/rates?date=2026-12-20");
  await page.getByRole("button", { name: "Previous day" }).click();
  await expect(page.getByLabel("Day", { exact: true })).toHaveValue("2026-12-17");
  await page.getByRole("button", { name: "Next day" }).click();
  await expect(page.getByLabel("Day", { exact: true })).toHaveValue("2026-12-18");
  await expect(page.getByRole("status")).toBeHidden();
  await page.getByLabel("Day", { exact: true }).fill("2004-01-05");
  await page.getByLabel("Rates for 1 unit of").selectOption("CYP");

  await expect(page).toHaveURL("/rates?date=2004-01-05&base=CYP");
  await page.reload();

  await expect(page.getByRole("button", { name: "Rate for 1 CYP" })).toBeVisible();
  await expect(page.getByLabel("Day", { exact: true })).toHaveValue("2004-01-05");
  await expect(page.getByLabel("Rates for 1 unit of")).toHaveValue("CYP");
});

test("a base without a rate that day is explained", async ({ page }) => {
  await page.goto("/rates?date=2026-12-18&base=CYP");

  await expect(page.getByRole("alert")).toHaveText("No reference rate for CYP on 2026-12-18");
  await expectUsablePage(page);
});

test("the column headings stay in view in a long table", async ({ page }) => {
  await page.goto("/rates?date=2026-12-18");
  await page.getByRole("rowheader", { name: /ZAR/ }).scrollIntoViewIfNeeded();
  await page.mouse.wheel(0, 200);

  await expect(page.getByRole("button", { name: "Rate for 1 EUR" })).toBeInViewport();
});

test("a day without rates is refused", async ({ page }) => {
  await page.goto("/rates?date=1998-12-31");

  await expect(page.getByText("The first rates are from 4 January 1999")).toBeVisible();
  await expectUsablePage(page);
});

test("the rates can be searched, sorted and downloaded", async ({ page }) => {
  await page.goto("/rates?date=2026-12-20");
  await page.getByRole("button", { name: "Rate for 1 EUR" }).click();
  await expect(page.getByRole("rowheader").first()).toContainText("GBP");
  await page.getByLabel("Find a currency").fill("dollar");
  await expect(page.getByRole("rowheader")).toHaveCount(3);

  const downloading = page.waitForEvent("download");
  await page.getByRole("button", { name: "Download CSV" }).click();
  const download = await downloading;

  expect(download.suggestedFilename()).toBe("fx-rates-EUR-2026-12-18.csv");
  const lines = (await readFile(await download.path(), "utf8")).split("\r\n");
  expect(lines).toHaveLength(15);
  expect(lines[0]).toBe("date,base,currency,name,rate");
  expect(lines[1]).toBe("2026-12-18,EUR,AUD,Australian Dollar,1.6412");
  expect(lines).toContain("2026-12-18,EUR,IDR,Indonesian Rupiah,19709.66");
});
