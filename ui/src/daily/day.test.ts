// @vitest-environment node
import { describe, expect, it } from "vitest";
import { addDays, dayProblem, todayUtc } from "./day";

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
