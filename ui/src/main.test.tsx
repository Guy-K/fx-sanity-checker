import { act, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

describe("main", () => {
  beforeEach(() => {
    vi.resetModules();
  });

  afterEach(() => {
    document.body.replaceChildren();
  });

  it("renders the application into the root element", async () => {
    const root = document.createElement("div");
    root.id = "root";
    document.body.append(root);

    await act(() => import("./main"));

    expect(root).toContainElement(screen.getByRole("heading", { level: 1 }));
  });

  it("fails with a clear message when the root element is missing", async () => {
    await expect(import("./main")).rejects.toThrow("The page has no #root element");
  });
});
