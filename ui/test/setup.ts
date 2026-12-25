import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, beforeEach, vi } from "vitest";

// Tests make no network calls. One that needs a response stubs fetch itself.
beforeEach(() => {
  vi.stubGlobal("fetch", () => {
    throw new Error("Tests must not call the network");
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
