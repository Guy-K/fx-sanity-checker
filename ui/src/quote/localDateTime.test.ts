// @vitest-environment node
import { expect, it } from "vitest";
import { localDateTime } from "./localDateTime";

it.each([
  [new Date(2026, 0, 2, 3, 4, 5, 678), { day: "2026-01-02", time: "03:04" }],
  [new Date(2026, 11, 24, 23, 59, 59), { day: "2026-12-24", time: "23:59" }],
])("splits %s in the user's time zone, to the minute", (date, parts) => {
  expect(localDateTime(date)).toEqual(parts);
});
