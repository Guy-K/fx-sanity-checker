// @vitest-environment node
import { expect, it } from "vitest";
import { localDateTime } from "./localDateTime";

it.each([
  [new Date(2026, 0, 2, 3, 4, 5, 678), "2026-01-02T03:04:05"],
  [new Date(2026, 11, 24, 23, 59, 59), "2026-12-24T23:59:59"],
])("writes %s in the user's time zone, to the second", (date, text) => {
  expect(localDateTime(date)).toBe(text);
});
