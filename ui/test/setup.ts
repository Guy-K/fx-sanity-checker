import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, beforeEach, vi } from "vitest";
import { stubScreen } from "./screenSize";

// jsdom has no layout, so it leaves this out. Some tests run without jsdom.
if (typeof Element !== "undefined") {
  Element.prototype.scrollIntoView = () => {};
}

// Tests make no network calls. One that needs a response stubs fetch itself.
beforeEach(() => {
  stubScreen(false);
  vi.stubGlobal("fetch", () => {
    throw new Error("Tests must not call the network");
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
