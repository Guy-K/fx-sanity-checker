// @vitest-environment node
import { describe, expect, it, vi } from "vitest";
import { addDays, dayProblem, nextDayWithRates, previousDayWithRates, todayUtc } from "./day";

const TODAY = "2026-12-25";

describe("dayProblem", () => {
  it.each(["1999-01-04", "2026-12-20", "2026-12-25"])("accepts %s", (day) => {
    expect(dayProblem(day, TODAY)).toBeUndefined();
  });

  it.each([
    ["", "Choose a day"],
    ["2026-02-30", "Choose a day"],
    ["18/12/2026", "Choose a day"],
    ["1999-01-03", "The first rates are from 4 January 1999"],
    ["0002-12-18", "The first rates are from 4 January 1999"],
    ["2026-12-26", "Choose today or an earlier day"],
  ])("refuses %j: %s", (day, problem) => {
    expect(dayProblem(day, TODAY)).toBe(problem);
  });
});

describe("addDays", () => {
  it.each([
    ["2026-12-20", 1, "2026-12-21"],
    ["2026-12-31", 1, "2027-01-01"],
    ["2024-03-01", -1, "2024-02-29"],
    // The clocks change in Europe on this night.
    ["2026-03-29", 1, "2026-03-30"],
  ])("%s and %i is %s", (day, days, result) => {
    expect(addDays(day, days)).toBe(result);
  });
});

it("todayUtc uses the service's time zone", () => {
  expect(todayUtc(new Date("2026-12-25T23:30:00-05:00"))).toBe("2026-12-26");
});

describe("stepping between days with rates", () => {
  // Friday 25 December is a holiday, and so is Monday 28 December here.
  const PUBLISHED = ["2026-12-23", "2026-12-24", "2026-12-29", "2026-12-30"];
  const service = () =>
    vi.fn(async (day: string) => PUBLISHED.findLast((published) => published <= day) ?? "");

  it.each([
    ["2026-12-30", "2026-12-29"],
    ["2026-12-29", "2026-12-24"],
    ["2026-12-24", "2026-12-23"],
  ])("goes back from %s to %s", async (day, previous) => {
    expect(await previousDayWithRates(day, service())).toBe(previous);
  });

  it.each([
    ["2026-12-23", "2026-12-24"],
    ["2026-12-24", "2026-12-29"],
    ["2026-12-29", "2026-12-30"],
  ])("goes forward from %s to %s", async (day, next) => {
    expect(await nextDayWithRates(day, "2026-12-30", service())).toBe(next);
  });

  it("asks the service about working days only, and not about the newest day", async () => {
    const publishedOn = service();

    await nextDayWithRates("2026-12-24", "2026-12-29", publishedOn);

    expect(publishedOn.mock.calls).toEqual([["2026-12-25"], ["2026-12-28"]]);
  });
});
