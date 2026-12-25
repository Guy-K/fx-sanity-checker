import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { App } from "./App";

describe("App", () => {
  it("names the application in the page heading", () => {
    render(<App />);

    expect(
      screen.getByRole("heading", { level: 1, name: "FX Rate Sanity Checker" }),
    ).toBeInTheDocument();
  });

  it("says that the rates are daily and not live prices", () => {
    render(<App />);

    expect(screen.getByRole("main")).toHaveTextContent(
      "Reference rates are published once per working day. They are not live prices.",
    );
  });
});
