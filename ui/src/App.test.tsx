import { screen, within } from "@testing-library/react";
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

  it("names the page in the title while it loads", async () => {
    document.title = "Rates by day";
    renderApp();

    expect(document.title).toBe("FX Rate Sanity Checker");
    await screen.findByLabelText("Bid");
  });

  it("says when there is no page at the address, and leads back", async () => {
    const user = renderApp("/rate");

    expect(screen.getByRole("heading", { level: 2, name: "Page not found" })).toBeInTheDocument();
    expect(document.title).toBe("Page not found – FX Rate Sanity Checker");
    await user.click(within(screen.getByRole("main")).getByRole("link", { name: "Check a quote" }));

    expect(await screen.findByLabelText("Bid")).toBeInTheDocument();
    expect(window.location.pathname).toBe("/");
  });

  it("says that the rates are daily and not live prices", async () => {
    renderApp();

    expect(
      await screen.findByText(/published once per working day. They are not live prices/),
    ).toBeInTheDocument();
  });
});
