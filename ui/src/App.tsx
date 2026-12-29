import { NavLink, Route, Routes } from "react-router";
import { DailyRatesPage } from "./daily/DailyRatesPage";
import { NotFoundPage } from "./NotFoundPage";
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
        <nav aria-label="Pages">
          <NavLink to="/">Check a quote</NavLink>
          <NavLink to="/rates">Rates by day</NavLink>
        </nav>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<QuoteCheckPage />} />
          <Route path="/rates" element={<DailyRatesPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </main>
    </>
  );
}
