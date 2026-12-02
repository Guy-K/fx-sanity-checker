# FX Rate Sanity Checker

A small Java 25 / Spring Boot service that checks an FX quote against European Central Bank reference rates. Built in a day with Cursor's agent inside strict quality gates; see [How it was built](#how-it-was-built).

> Personal learning project, not production software. ECB reference rates are published once per working day (around 16:00 CET), so this is a sanity check, not a pricing engine.

## What it does

The service loads the latest ECB reference rates from the [Frankfurter API](https://frankfurter.dev) and keeps them in memory for 15 minutes. Quote checks and cross rates both use the euro book, so a cross pair such as GBP/JPY is priced as `JPY per EUR / GBP per EUR`.

- `GET /api/v1/rates/latest?base=EUR` returns the latest book for an ISO 4217 base. `base` is case-insensitive.
- `GET /api/v1/rates/cross?from=GBP&to=JPY` returns one cross rate through EUR, at scale 6, half-even. `from` and `to` must be different known currencies.
- `POST /api/v1/quotes/check` checks one bid/ask quote and returns `PASS`, `WARN` or `FAIL`. The status is the worst finding. A quote exactly on a limit passes; a rule fires only when the figure is greater than the limit.

Mid is `(bid + ask) / 2`. Spread and deviation are in basis points: `(ask - bid) / mid × 10,000` and `abs(mid - reference) / reference × 10,000`.

| Code | Condition | Severity |
|---|---|---|
| `NON_POSITIVE_PRICE` | bid or ask is zero or negative | FAIL |
| `CROSSED_OR_LOCKED` | ask is less than or equal to bid | FAIL |
| `SPREAD_TOO_WIDE` | spread is above `max-spread-bps` (default 20) | WARN |
| `DEVIATION_TOO_LARGE` | deviation from the reference is above `max-deviation-bps` (default 100) | FAIL |
| `STALE_QUOTE` | the quote is older than `max-quote-age` (default 5 minutes) | WARN |
| `FUTURE_QUOTE` | the timestamp is more than 5 seconds ahead of the server clock | FAIL |
| `STALE_REFERENCE` | the reference date is more than `max-reference-age-days` old (default 4 calendar days) | WARN |

A zero or negative price is still HTTP 200. Spread and deviation are left null in that case, because the ratios are not meaningful. The 5-second future allowance is fixed. The other four limits are `fxcheck.policy.*` in `src/main/resources/application.yaml`.

## Run it

Requires Java 25. The Maven wrapper is in the repo, so a separate Maven install is unnecessary.

```bash
./mvnw spring-boot:run
```

The server listens on port 8080. `server.port` changes that. Reference rates are fetched from `fxcheck.frankfurter.base-url`, which defaults to `https://api.frankfurter.dev/v1`. The connect timeout is 2 seconds and the read timeout is 5 seconds. The host comes from that setting only.

A packaged jar:

```bash
./mvnw -B package
java -jar target/fx-sanity-checker-0.0.1-SNAPSHOT.jar
```

## Try it

Start the service, then call it. These requests call Frankfurter for the current book. The test suite replays `src/test/resources/frankfurter/latest-eur.json` and makes no network calls.

```bash
curl -s 'http://localhost:8080/api/v1/rates/latest?base=EUR'
```

The body has `base` (the currency code), `date` (the ECB reference date) and `rates` (each currency code mapped to its rate). The figures change with the published book.

```bash
curl -s 'http://localhost:8080/api/v1/rates/cross?from=GBP&to=JPY'
```

The body has `base` (always `EUR`, the book the rate was crossed through), `from`, `to`, `rate` (units of `to` per one unit of `from`, scale 6) and `date`.

For a quote, use a UTC timestamp from the last five minutes. An older one is `WARN` with `STALE_QUOTE`. More than five seconds in the future is `FAIL` with `FUTURE_QUOTE`. `pair` accepts `EURUSD` or `EUR/USD`, in any case. `bid` and `ask` are JSON numbers. A scale outside -16 to 16 is rejected before the check runs.

```bash
curl -s -X POST http://localhost:8080/api/v1/quotes/check \
  -H 'content-type: application/json' \
  -d "{\"pair\":\"EURUSD\",\"bid\":1.0841,\"ask\":1.0843,\"timestamp\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
```

The body has `status`, `findings`, `mid`, `referenceRate`, `spreadBps` and `deviationBps`. Each finding has `code`, `severity` and `message`. A mid more than 100 basis points from the current reference is `FAIL` with `DEVIATION_TOO_LARGE`. Several findings can be returned together, and the status is the worst of them.

The check loads the euro book before it applies the rules, so this call also needs Frankfurter. A zero bid is then HTTP 200 with a `FAIL`, and the ratios are null:

```bash
curl -s -X POST http://localhost:8080/api/v1/quotes/check \
  -H 'content-type: application/json' \
  -d "{\"pair\":\"EURUSD\",\"bid\":0,\"ask\":1.0843,\"timestamp\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
```

```json
{
  "status": "FAIL",
  "findings": [
    {
      "code": "NON_POSITIVE_PRICE",
      "severity": "FAIL",
      "message": "Bid and ask must both be positive"
    }
  ],
  "mid": null,
  "referenceRate": null,
  "spreadBps": null,
  "deviationBps": null
}
```

A bad currency is a problem detail, `application/problem+json`, with no stack trace:

```bash
curl -s -i 'http://localhost:8080/api/v1/rates/latest?base=QQQ'
```

```json
{
  "detail": "The request is not valid",
  "instance": "/api/v1/rates/latest",
  "status": 400,
  "title": "Bad Request",
  "type": "about:blank",
  "errors": [{ "field": "base", "message": "must be an ISO 4217 currency code" }]
}
```

Validation failures include `errors`. A malformed body does not: the detail is `The request body could not be read`. A cross, and a quote whose bid and ask are both positive, look the pair up in the euro book. A known currency missing from that book is then 400 with `No reference rate for …`. A zero or negative price skips that lookup and stays the 200 `FAIL` above. When Frankfurter cannot be reached, the status is 502 and the detail is `Reference rates are unavailable`.

Health, and nothing else under Actuator:

```bash
curl -s http://localhost:8080/actuator/health
```

```json
{ "status": "UP" }
```

## Quality gates

`./mvnw -B verify` is the Java build. It runs the tests, then fails the build on bad formatting, on JaCoCo below the line, or on a SpotBugs finding. PIT is a separate command. Reports from CI are uploaded as the `quality-reports` artefact (`target/site/jacoco/`, `target/pit-reports/`, `target/spotbugsXml.xml`).

| Gate | Tool | How to run it |
|---|---|---|
| Formatting | google-java-format, through Spotless. `spotless:check` is bound to `verify`. | `./mvnw -B spotless:check`. Fix with `./mvnw spotless:apply`. Once per clone, `git config core.hooksPath .githooks` runs the same check before each commit. |
| Tests | JUnit 5, AssertJ, Mockito, `MockRestServiceServer`, `@WebMvcTest`. Tests do not call the network. | `./mvnw -B test` |
| Coverage | JaCoCo. The bundle must cover 80% of lines and 70% of branches. The check excludes `**/*Application.class`. | `./mvnw -B verify`. The HTML report is `target/site/jacoco/index.html`. |
| Test strength | PIT, on `io.github.guyk.fxcheck.domain.*` only, mutation score at least 70%. It is not part of `verify`. | `./mvnw -B org.pitest:pitest-maven:mutationCoverage` |
| Bugs and security patterns | SpotBugs, effort Max, threshold Medium, with the FindSecBugs plugin. `spotbugs:check` is bound to `verify`. | `./mvnw -B verify`. The XML report is `target/spotbugsXml.xml`. |
| Architecture | ArchUnit. The `domain` package must not depend on `org.springframework`. | The test runs inside `./mvnw -B test` and `./mvnw -B verify`. |
| CI | GitHub Actions, `.github/workflows/ci.yml`. On a pull request and on a push to `main`: `./mvnw -B -ntp verify`, then the PIT command, because `domain/` exists. | Push the branch or open a pull request. |
| Code scanning | GitHub CodeQL, default setup, as described in `docs/PLAN.md`. This repo has no CodeQL workflow file. | Repository code scanning, when that setting is enabled. There is no local command. |
| Dependencies | Dependabot opens weekly updates for Maven, GitHub Actions, and pip under `/analysis`. Dependency review (`.github/workflows/dependency-review.yml`) fails a pull request on a high-severity alert. | Open a pull request. |
| Python | ruff and pytest, in the `python` CI job. | Not run on this tree. M6 was skipped, so there is no `analysis/` directory, and the job prints a skip and succeeds. The commands the job would run are `ruff check analysis`, `ruff format --check analysis` and `pytest analysis`. |

## How it was built

- Cursor's agent worked from [`AGENTS.md`](AGENTS.md), project rules in `.cursor/rules/` and a milestone plan in [`docs/PLAN.md`](docs/PLAN.md), writing tests first.
- M1 to M4 are in the tree: the build gates, the domain rules, the Frankfurter client, and this API. M5 (batch checks, per-pair policy, structured logging) and M6 (the Python history script) were skipped.
- Each milestone that was done went through three Cursor reviewer rules (security, tests, quality), CodeRabbit on the pull request, and CI, before it was reviewed and merged.
- What the agent did, and the columns still to fill in: [`docs/AI-LOG.md`](docs/AI-LOG.md).

## Limitations

- The reference is the ECB rate for one working day, fetched through Frankfurter and cached for 15 minutes. It is not a live market price, and the cache is local to the process.
- There is no persistence, authentication, UI or deployment.
- One quote per request, and one policy for every pair. Nothing is logged for each check. Those were M5.
- There is no script that flags unusual daily moves. That was M6. Dependabot still lists `/analysis`, and the Python CI job skips until that directory exists.
- A quote check always uses the euro book, including for a pair that does not contain EUR. `GET /rates/latest` is the call that takes another base.
- Reference age is calendar days on the UTC clock. Weekends count. Under the default of 4 days, Friday's rate is still inside the limit on the following Tuesday and outside it on Wednesday.
- The client calls Frankfurter v1 (`/v1/latest`). A live response from that host carried a deprecation link to v2. The general v2 book includes codes that are not ISO 4217, which this service rejects, so it has stayed on v1.
- Upstream failures become a 502 whose body is only `Reference rates are unavailable`. The upstream payload is not copied into the response.

## Data

Reference rates from the [Frankfurter API](https://frankfurter.dev), which publishes ECB data. The default base URL is `https://api.frankfurter.dev/v1`.
