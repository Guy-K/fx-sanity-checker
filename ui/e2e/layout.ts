import { AxeBuilder } from "@axe-core/playwright";
import { expect, type Page } from "@playwright/test";
import { layoutFaults } from "./layoutFaults";

/** Checks what every page must keep to, in whatever state it is in now. */
export async function expectUsablePage(page: Page) {
  await expectNoSidewaysScroll(page);
  await expectTidyLayout(page);
  await expectFingerSizedControls(page);
  for (const colorScheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme });
    const { violations } = await new AxeBuilder({ page }).analyze();
    expect(violations, `accessibility, ${colorScheme}`).toEqual([]);
  }
}

/** Nothing is cut off, overlaps, or is out of line with what is next to it. */
export async function expectTidyLayout(page: Page, situation = "layout") {
  // Tries again, because the page may still be moving after a change of size.
  await expect.poll(() => page.evaluate(layoutFaults), situation).toEqual([]);
}

export async function expectNoSidewaysScroll(page: Page) {
  const [content, screen] = await page.evaluate(() => [
    document.documentElement.scrollWidth,
    document.documentElement.clientWidth,
  ]);
  expect(content, "content width").toBeLessThanOrEqual(screen ?? 0);
}

/** 44 px each way. A radio button counts with the label around it. */
async function expectFingerSizedControls(page: Page) {
  const small = await page.locator("a, button, input, select").evaluateAll((controls) =>
    controls
      .map((control) => {
        const target = control.closest("label") ?? control;
        const { width, height } = target.getBoundingClientRect();
        return { control: control.outerHTML.slice(0, 80), width, height };
      })
      .filter(({ width, height }) => width > 0 && (width < 44 || height < 44)),
  );
  expect(small, "controls too small to tap").toEqual([]);
}
