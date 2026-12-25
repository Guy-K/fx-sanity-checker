import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it } from "vitest";
import { fakeApi } from "../test/fakeApi";
import { renderApp } from "../test/renderApp";
import { saved } from "../test/respond";

describe("App", () => {
  beforeEach(() => {
    fakeApi({
      "GET /rates/latest?base=EUR": [200, saved("latest-eur")],
      "GET /rates/cross?from=EUR&to=USD": [200, saved("cross-eur-usd")],
    });
  });

  it("names the application in the page heading", async () => {
    renderApp();

    expect(
      await screen.findByRole("heading", { level: 1, name: "FX Rate Sanity Checker" }),
    ).toBeInTheDocument();
  });

  it("says that the rates are daily and not live prices", async () => {
    renderApp();

    expect(
      await screen.findByText(/published once per working day. They are not live prices/),
    ).toBeInTheDocument();
  });
});
