import { QuoteCheckPage } from "./quote/QuoteCheckPage";

export function App() {
  return (
    <>
      <header>
        <h1>FX Rate Sanity Checker</h1>
        <p>
          Checks a quote against the European Central Bank reference rates. They are published once
          per working day. They are not live prices.
        </p>
      </header>
      <main>
        <QuoteCheckPage />
      </main>
    </>
  );
}
