import { QueryClientProvider } from "@tanstack/react-query";
import { render } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { BrowserRouter } from "react-router";
import { App } from "../src/App";
import { createQueryClient } from "../src/api/queries";

/** Renders the whole application at an address, with an empty cache and no wait before a retry. */
export function renderApp(address = "/") {
  window.history.replaceState(null, "", address);
  const client = createQueryClient({ retryDelay: 0 });
  render(
    <QueryClientProvider client={client}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}
