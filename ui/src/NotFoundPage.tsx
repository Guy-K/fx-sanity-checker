import { Link } from "react-router";

export function NotFoundPage() {
  return (
    <section className="card" aria-labelledby="not-found-heading">
      <title>Page not found – FX Rate Sanity Checker</title>
      <h2 id="not-found-heading">Page not found</h2>
      <p>There is no page at this address. It may have been typed wrongly.</p>
      <p>
        <Link className="link" to="/">
          Check a quote
        </Link>
      </p>
    </section>
  );
}
