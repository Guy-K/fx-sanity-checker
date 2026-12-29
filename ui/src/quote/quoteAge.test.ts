// @vitest-environment node
import { expect, it } from "vitest";
import { quoteAge } from "./quoteAge";

const NOW = new Date("2026-12-27T22:00:30Z");

it.each([
  ["2026-12-27T22:00:00Z", "less than a minute ago"],
  ["2026-12-27T22:00:30Z", "less than a minute ago"],
  ["2026-12-27T21:59:30Z", "1 minute ago"],
  ["2026-12-27T21:55:00Z", "5 minutes ago"],
  ["2026-12-27T21:00:31Z", "59 minutes ago"],
  ["2026-12-27T21:00:30Z", "1 hour ago"],
  ["2026-12-26T22:00:31Z", "23 hours ago"],
  ["2026-12-26T22:00:30Z", "1 day ago"],
  ["2026-01-05T09:30:00Z", "356 days ago"],
  ["2026-12-27T22:01:00Z", "in less than a minute"],
  ["2026-12-27T22:04:00Z", "in 3 minutes"],
  ["2026-12-28T22:00:30Z", "in 1 day"],
])("%s is %s", (time, age) => {
  expect(quoteAge(new Date(time), NOW)).toBe(age);
});

it("has no age without a time", () => {
  expect(quoteAge(new Date(""), NOW)).toBeUndefined();
});
