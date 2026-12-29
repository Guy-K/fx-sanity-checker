import { expect, type Page, test } from "@playwright/test";
import { expectNoSidewaysScroll, expectTidyLayout } from "./layout";
import { layoutFaults } from "./layoutFaults";

// Phones, both sides of the change to the wide layout, tablets and desktops.
const WIDTHS = [320, 360, 384, 412, 600, 767, 768, 820, 1024, 1280];

/** Text can be made twice as large (WCAG 2.2, 1.4.4), but not on the narrowest screens too. */
const LEAST_WIDTH_FOR_DOUBLE_TEXT = 600;

const NORMAL_FONT_SIZE = 16;

const TEXT_SIZES = [
  { name: "normal text", browser: 1, phone: 1 },
  { name: "text at 125% in the browser settings", browser: 1.25, phone: 1 },
  { name: "text at 130% in the phone settings", browser: 1, phone: 1.3 },
  { name: "text at 200% in the browser settings", browser: 2, phone: 1 },
  { name: "text at 200% in the phone settings", browser: 1, phone: 2 },
];

async function check(page: Page, bid: string, ask: string) {
  await page.getByLabel("Bid").fill(bid);
  await page.getByLabel("Ask").fill(ask);
  await page.getByRole("button", { name: "Check quote" }).click();
}

async function openForm(page: Page) {
  await page.goto("/");
  await expect(page.getByText("1 EUR = 1.0695 USD")).toBeVisible();
}

const STATES: Record<string, (page: Page) => Promise<void>> = {
  "the empty form": openForm,

  "a form with every field marked": async (page) => {
    await openForm(page);
    await page.getByLabel("Set time").check();
    await page.getByLabel("Date", { exact: true }).fill("");
    await page.getByRole("button", { name: "Check quote" }).click();
    await expect(page.getByText("Enter a price")).toHaveCount(2);
    await expect(page.getByText("Enter the date and time of the quote")).toBeVisible();
  },

  "a form with one price marked": async (page) => {
    await openForm(page);
    await check(page, "1.0694", "");
    await expect(page.getByText("Enter a price")).toHaveCount(1);
  },

  "a pair of the same currency": async (page) => {
    await openForm(page);
    await page.getByLabel("Quote currency").selectOption("EUR");
    await check(page, "1", "1.1");
    await expect(page.getByLabel("Quote currency")).toHaveAttribute("aria-invalid", "true");
  },

  "an outdated result with findings": async (page) => {
    await openForm(page);
    await check(page, "1.2", "1.21");
    await expect(page.getByText("Over the limit of 100")).toBeVisible();
    await page.getByLabel("Bid").fill("1.3");
    await expect(page.getByText("The form has changed since this check")).toBeVisible();
  },

  "a result for a pair with long prices": async (page) => {
    await openForm(page);
    await page.getByLabel("Base currency").selectOption("IDR");
    await page.getByLabel("Quote currency").selectOption("GBP");
    await page.getByLabel("Set time").check();
    await check(page, "0.00004247", "0.00004248");
    await expect(page.getByRole("heading", { name: "PASS" })).toBeVisible();
    await expect(page.getByText("Limits on age")).toBeVisible();
  },

  "a service that is down": async (page) => {
    await openForm(page);
    await page.route("**/quotes/check", (route) => route.abort());
    await check(page, "1.0694", "1.0696");
    await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
  },

  "the latest rates": async (page) => {
    await openForm(page);
    // Opened by hand, so that it stays open on a phone. On a wide screen it starts open.
    const heading = page.getByRole("heading", { name: "Latest rates" });
    const search = page.getByLabel("Find a currency");
    if (await search.isVisible()) {
      await heading.click();
      await expect(search).toBeHidden();
    }
    await heading.click();
    await page.getByLabel("Rates for 1 unit of").selectOption("IDR");
    await expect(page.getByRole("button", { name: "Rate for 1 IDR" })).toBeVisible();
  },

  "the rates of a Sunday": async (page) => {
    await page.goto("/rates?date=2026-12-20&base=IDR");
    await expect(page.getByRole("status")).toContainText("from 18 December 2026");
  },

  "a day without rates": async (page) => {
    await page.goto("/rates?date=1998-12-31");
    await expect(page.getByText("The first rates are from 4 January 1999")).toBeVisible();
  },

  "an unknown base": async (page) => {
    await page.goto("/rates?date=2026-12-18&base=XYZ");
    await expect(page.getByText("XYZ is not a currency")).toBeVisible();
  },

  "a mistyped address": async (page) => {
    await page.goto("/rate");
    await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  },
};

/** The browser setting. Everything in rem follows it, and so does the width of the layouts. */
async function setBrowserText(page: Page, scale: number) {
  const session = await page.context().newCDPSession(page);
  await session.send("Page.setFontSizes", { fontSizes: { standard: NORMAL_FONT_SIZE * scale } });
}

/** The phone setting, in an app that shows web pages. Only the text follows it, and not rem. */
async function setPhoneText(page: Page, scale: number) {
  await page.evaluate((factor) => {
    const elements = [...document.querySelectorAll<HTMLElement>("body, body *")];
    for (const element of elements) {
      element.style.fontSize = "";
    }
    const sizes = elements.map((element) => Number.parseFloat(getComputedStyle(element).fontSize));
    elements.forEach((element, index) => {
      element.style.fontSize = `${(sizes[index] ?? 0) * factor}px`;
    });
  }, scale);
}

/** By then the page has moved its parts to where they go at a new width. */
async function nextFrame(page: Page) {
  await page.evaluate(
    () => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))),
  );
}

for (const [state, open] of Object.entries(STATES)) {
  for (const { name, browser, phone } of TEXT_SIZES) {
    test(`${state} lines up on every screen, with ${name}`, async ({ page }) => {
      await setBrowserText(page, browser);
      await open(page);
      const isDouble = browser === 2 || phone === 2;
      for (const width of WIDTHS) {
        if (isDouble && width < LEAST_WIDTH_FOR_DOUBLE_TEXT) {
          continue;
        }
        await page.setViewportSize({ width, height: 800 });
        await nextFrame(page);
        if (phone !== 1) {
          await setPhoneText(page, phone);
        }
        await expectTidyLayout(page, `${width} px wide`);
        await expectNoSidewaysScroll(page);
      }
    });
  }
}

const STYLE = `<style>
  body { font: 16px/1.5 sans-serif; margin: 0; padding: 16px; width: 300px }
  .row { display: grid; gap: 12px; grid-template-columns: 1fr 1fr; align-items: start }
  .row > div { display: grid; gap: 4px }
  input, button, select { font: inherit; box-sizing: border-box; min-width: 0; width: 100% }
</style>`;

const price = (label: string, input = "") =>
  `<div><label for="${label}">${label}</label><input id="${label}" ${input}></div>`;

/** Each has one mistake that is easy to see and that other checks do not notice. */
const MISTAKES = [
  {
    mistake: "a hint that wraps next to one of two fields",
    html: `<div class="row">${price("Bid")}${price("Ask <br>You buy at")}</div>`,
    fault: /^input "Bid" .* is not level with input "Ask/,
  },
  {
    mistake: "a button that is taller than the one next to it",
    html: '<div class="row"><button>Now</button><button>Set<br>time</button></div>',
    fault: /^button "Now" .* is not level with button "Set/,
  },
  {
    mistake: "a price that is cut off",
    html: `<div class="row">${price("Bid", 'value="1.06751234567890"')}</div>`,
    fault: /^the content of input "Bid" is cut off/,
  },
  {
    mistake: "an example that is cut off",
    html: `<div class="row">${price("Find", 'type="search" placeholder="A code or a long name"')}</div>`,
    fault: /^the content of input "Find" is cut off/,
  },
  {
    mistake: "a date that is cut off",
    html: `<div style="width: 80px">${price("Day", 'type="date"')}</div>`,
    fault: /^the content of input "Day" is cut off/,
  },
  {
    mistake: "a currency that is cut off",
    html: '<select aria-label="Base" style="width: 90px"><option>USD – US Dollar</option></select>',
    fault: /^the content of select "Base" is cut off/,
  },
  {
    mistake: "a caption that touches the button above it",
    html: "<button>Check quote</button><div>Never stored</div>",
    fault: /^text "Never stored" is less than 4 px from button "Check quote"/,
  },
  {
    mistake: "text on top of other text",
    html: '<div>Euro</div><div style="margin-top: -12px">Dollar</div>',
    fault: /^text "Euro" overlaps text "Dollar"/,
  },
  {
    mistake: "buttons on top of each other",
    html: '<button>One</button><button style="margin-top: -8px">Two</button>',
    fault: /^button "One" overlaps button "Two"/,
  },
  {
    mistake: "text that sticks out of its box",
    html: '<div style="width: 40px">Unbreakable</div>',
    fault: /^text "Unbreakable" does not fit in its div/,
  },
  {
    mistake: "a table that is too wide",
    html: '<table aria-label="Rates" style="width: 310px"><tr><td>1.0695</td></tr></table>',
    fault: /^table "Rates" is wider than the space for it/,
  },
];

for (const { mistake, html, fault } of MISTAKES) {
  test(`the layout check notices ${mistake}`, async ({ page }) => {
    await page.setContent(STYLE + html);

    expect(await page.evaluate(layoutFaults)).toContainEqual(expect.stringMatching(fault));
  });
}

test("the layout check accepts fields that line up", async ({ page }) => {
  await page.setContent(
    `${STYLE}<div class="row">${price("Bid", 'value="1.0695"')}${price("Ask", 'value="1.0697"')}</div>`,
  );

  expect(await page.evaluate(layoutFaults)).toEqual([]);
});
