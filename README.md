# FX Rate Sanity Checker

A small Java 25 / Spring Boot service that checks an FX quote against European Central Bank reference rates, plus a Python script that flags unusual daily moves. Built in a day with Cursor's agent inside strict quality gates; see [How it was built](#how-it-was-built).

> Personal learning project, not production software. ECB reference rates are published once per working day (around 16:00 CET), so this is a sanity check, not a pricing engine.

## What it does

The service loads the latest ECB reference rates from the [Frankfurter API](https://frankfurter.dev) and keeps them in memory for 15 minutes. Quote checks and cross rates both use the euro book, so a cross pair such as GBP/JPY is priced as `JPY per EUR / GBP per EUR`.

- `GET /api/v1/rates/latest?base=EUR` returns the latest book for an ISO 4217 base. `base` is case-insensitive.
- `GET /api/v1/rates/daily?date=2026-12-20&base=EUR` returns the book that applied on a day, from 4 January 1999 to today (UTC). On a weekend or holiday that is the last one before it: `requestedDate` is the day asked for and `date` is the day it was published. Currencies that have since been replaced are included. The 100 days used last are kept for 15 minutes.
- `GET /api/v1/rates/cross?from=GBP&to=JPY` returns one cross rate through EUR, at scale 6, half-even. `from` and `to` must be different known currencies.
- `GET /api/v1/quotes/limits?pair=EURUSD` returns the limits a quote for that pair is checked against, including any that are set for that pair alone.
- `POST /api/v1/quotes/check-batch` checks 1 to 100 quotes against one book and returns one result per quote, in order.
- `POST /api/v1/quotes/check` checks one bid/ask quote and returns `PASS`, `WARN` or `FAIL`. The status is the worst finding. A quote exactly on a limit passes; a rule fires only when the figure is greater than the limit.

Mid is `(bid + ask) / 2`. Spread and deviation are in basis points: `(ask - bid) / mid × 10,000` and `abs(mid - reference) / reference × 10,000`. The reference in a quote check is not rounded to scale 6, because that would leave a pair such as IDR/USD two significant digits.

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

One pair can have its own limits. A limit left out keeps the default:

```yaml
fxcheck:
  policy:
    pairs:
      USDTRY:
        max-spread-bps: 50
        max-deviation-bps: 300
```

The entry covers USD/TRY only, not TRY/USD. An unknown currency, a negative limit, or the same pair twice stops the service at startup.

Each result is logged at INFO as one line with `pair`, `status`, `findings`, `spreadBps` and `deviationBps`. The prices and the request body are not logged. The console log is plain text. To get JSON in ECS format, with those values as separate fields, set `logging.structured.format.console`:

```bash
LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs ./mvnw spring-boot:run
```

The UI has two pages. `/` checks a quote, and shows each figure against its limit, the reference rate for the pair and the latest rates. `/rates` shows all rates for a day, with a search and a CSV download; the day and base are in the address, as in `/rates?date=2026-12-18&base=GBP`. Both work on a phone.

`analysis/fx_anomalies.py` reads one pair's Frankfurter history and prints the published days whose daily log return has an absolute sample z-score above a threshold. The default is 3. The return is the natural log of the rate divided by the previous published rate, so a Monday uses Friday and includes the weekend. The z-score uses the sample mean and sample standard deviation of those returns, and the day itself is inside that sample. A day is printed only when the absolute z-score is greater than the threshold.

## Run it

Requires Java 25. The Maven wrapper is in the repo, so a separate Maven install is unnecessary.

```bash
./mvnw spring-boot:run
```

The server listens on port 8080. `server.port` changes that. Reference rates are fetched from `fxcheck.frankfurter.base-url`, which defaults to `https://api.frankfurter.dev/v1`. The connect timeout is 2 seconds and the read timeout is 5 seconds. The host comes from that setting only.

A packaged jar, with the UI on `http://localhost:8080`. Without the first line, the jar has the API only:

```bash
(cd ui && npm ci && npm run build)
./mvnw -B package
java -jar target/fx-sanity-checker-0.0.1-SNAPSHOT.jar
```

The UI needs Node 22.22.2 or later in the 22 line, 24.15 or later in the 24 line, or 26 and above. With the service running, start the dev server, which passes `/api` through to port 8080:

```bash
cd ui
npm ci
npm run dev
```

## Daily moves

Requires Python 3.12. From `analysis/`:

```bash
python -m fx_anomalies --pair EURGBP --days 90
```

From the repo root the same command needs `PYTHONPATH=analysis`. `--pair` accepts `EURGBP` or `EUR/GBP`. `--days` is a whole number from 1 to 99999. The window runs from that many UTC calendar days before today through today, both ends included. `--threshold` defaults to 3.

The host is fixed at `https://api.frankfurter.dev/v1`. The call times out after 5 seconds, and a response over 1,000,000 bytes is rejected. A bad pair or a failed call prints one sentence on stderr and exits 1. A bad argument exits 2. A window with no day above the threshold prints `no unusual moves` and exits 0.

The currencies are the 30 codes Frankfurter v1 published on 2 Dec 2026. `QQQ`, and an ISO code that book does not publish such as `AED`, are rejected before a request. The tests replay `analysis/tests/fixtures/eurgbp-2026-09-03-2026-12-02.json` and do not call the network. On that window the default threshold prints `no unusual moves`. `--threshold 2` prints 2026-10-02 and 2026-11-19.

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

A batch wraps the same quotes in `quotes` and returns `results` in the same order:

```bash
NOW=$(date -u +%Y-%m-%dT%H:%M:%SZ)
curl -s -X POST http://localhost:8080/api/v1/quotes/check-batch \
  -H 'content-type: application/json' \
  -d "{\"quotes\":[{\"pair\":\"EURUSD\",\"bid\":1.0841,\"ask\":1.0843,\"timestamp\":\"$NOW\"},{\"pair\":\"GBPUSD\",\"bid\":1.3001,\"ask\":1.3003,\"timestamp\":\"$NOW\"}]}"
```

An empty list or more than 100 quotes is a 400. So is a batch with one invalid quote, or one currency missing from the euro book: the whole batch is rejected, and nothing in it is logged. The limit counts quotes after the body has been read; the service does not cap the size of a request body.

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
curl -s 'http://localhost:8080/api/v1/rates/latest?base=QQQ'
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

## Libraries

These are the libraries and build plugins the project declares itself, and the main ones that Spring Boot brings in. Versions are in [`pom.xml`](pom.xml) and [`ui/package.json`](ui/package.json).

### Backend

| Library | Used in | What it does here |
|---|---|---|
| Spring Boot Web MVC (`spring-boot-starter-webmvc`) | App | Runs the REST API and serves the UI, on embedded Tomcat. Its `RestClient` calls Frankfurter. |
| Spring Boot Validation (`spring-boot-starter-validation`) | App | Checks requests and settings against Jakarta Validation annotations, through Hibernate Validator. |
| Spring Boot Actuator (`spring-boot-starter-actuator`) | App | Provides the health endpoint. |
| Jackson | App | Reads and writes JSON. Comes with Spring Boot. |
| SLF4J and Logback | App | Write the log. Come with Spring Boot. |
| Spring Boot test starters (`-webmvc-test`, `-validation-test`, `-actuator-test`) | Tests | Start all or part of the app in a test, call it with MockMvc and stand in for Frankfurter. |
| JUnit | Tests | Runs the tests. Comes with the test starters. |
| AssertJ | Tests | Readable assertions. Comes with the test starters. |
| Mockito | Tests | Replaces a class with a stand-in. Comes with the test starters. |
| ArchUnit (`archunit-junit5`) | Tests | Checks that the `domain` package does not depend on Spring. |
| Spring Boot Maven plugin | Build | Packages the app as one runnable jar. |
| Maven Resources plugin | Build | Copies the built UI into the jar. |
| Spotless, with google-java-format | Build | Checks and fixes Java formatting. |
| JaCoCo | Build | Measures test coverage and fails the build below the limits. |
| SpotBugs, with FindSecBugs | Build | Looks for bugs and security problems in the compiled code. |
| PIT, with its JUnit 5 plugin | Build | Changes the domain code in small ways to check that a test fails. |

### Frontend

| Library | Used in | What it does here |
|---|---|---|
| React (`react`, `react-dom`) | App | Builds the pages from components and draws them in the browser. |
| React Router (`react-router`) | App | Switches between `/` and `/rates`, and keeps the day and base in the address. |
| TanStack Query (`@tanstack/react-query`) | App | Calls the API and handles loading, errors and caching. |
| Zod (`zod`) | App | Checks that each API response has the expected shape. |
| Vitest (`vitest`, `@vitest/coverage-v8`) | Tests | Runs the unit and component tests and measures their coverage. |
| Testing Library (`@testing-library/react`, `dom`, `user-event`, `jest-dom`) | Tests | Finds elements, types and clicks as a user would, and adds assertions about the page. |
| jsdom (`jsdom`) | Tests | Stands in for a browser in the component tests. |
| Playwright (`@playwright/test`) | Tests | Tests the packaged app in a real browser, at desktop and phone sizes. |
| axe (`@axe-core/playwright`) | Tests | Checks each page for accessibility problems during the browser tests. |
| Stryker (`@stryker-mutator/core`, `vitest-runner`) | Tests | Changes the `.ts` code in small ways to check that a test fails. |
| TypeScript (`typescript`) | Build | Adds types to JavaScript and checks them. |
| Vite (`vite`, `@vitejs/plugin-react`) | Build | Runs the development server and builds the files for the browser. |
| Biome (`@biomejs/biome`) | Build | Checks and fixes formatting, and finds common mistakes. |
| Type definitions (`@types/node`, `@types/react`, `@types/react-dom`) | Build | Give TypeScript the types for Node and React. |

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
| CI | GitHub Actions, `.github/workflows/ci.yml`. On a pull request, on a push to `main`, and when started by hand (`workflow_dispatch`): `./mvnw -B -ntp verify`, then the PIT command, because `domain/` exists. | Push the branch, open a pull request, or run the workflow by hand. |
| Code scanning | GitHub CodeQL, default setup, as described in `docs/PLAN.md`. This repo has no CodeQL workflow file. | Repository code scanning, when that setting is enabled. There is no local command. |
| Dependencies | Dependabot opens weekly updates for Maven, GitHub Actions, npm under `/ui`, and pip under `/analysis`. Dependency review (`.github/workflows/dependency-review.yml`) fails a pull request on a high-severity alert. | Open a pull request. |
| Python | ruff (E, F, I, UP, B) and pytest. The `python` CI job installs them when `analysis/` exists and runs the three commands. Tests read a saved fixture and do not call the network. | `ruff check analysis`, `ruff format --check analysis`, and `pytest analysis`. |
| UI | Biome, `tsc`, Vitest with coverage at 80% of lines and 70% of branches, and the Vite build. Stryker runs separately on the `.ts` files in `ui/src`, mutation score at least 70%. The `ui` CI job runs them all. Tests replay responses saved from the service in `ui/test/fixtures/` and do not call the network. | In `ui/`: `npm ci`, then `npm run verify` and `npm run mutation`. Fix formatting with `npm run format`. The pre-commit hook runs `npm run lint` when a commit touches `ui/`. |
| UI in a browser | Playwright, on a desktop, a phone and a 320 px screen, against the packaged jar with a stand-in for Frankfurter (`ui/e2e/frankfurter.mjs`). Each page is also checked for accessibility with axe in light and dark, for sideways scrolling, for controls smaller than 44 px, and for a tidy layout. `ui/e2e/layout.spec.ts` checks the layout of every page at ten widths and with larger text: nothing may be cut off, overlap, or be out of line with what is next to it. The `e2e` CI job runs it. | In `ui/`: `npm run build`. Then `./mvnw package`, and in `ui/`: `npx playwright install chromium` once, and `npm run e2e`. |

## How it was built

- Cursor's agent worked from [`AGENTS.md`](AGENTS.md), project rules in `.cursor/rules/` and a milestone plan in [`docs/PLAN.md`](docs/PLAN.md), writing tests first.
- M1 to M4 and M6 were built first, and M7 finished this README and the AI log: the build gates, the domain rules, the Frankfurter client, this API, and the daily-move script. M5 (batch checks, per-pair policy, structured logging) was added later, with Claude Code.
- Every pull request had CI, and those for M1 to M4, M6 and M7 had CodeRabbit. M5 did not. M4, M5 and M6 also went through the three Cursor reviewer rules (security, tests, quality); time was short, so M1 to M3 did not. I reviewed and merged each pull request, except M4, which the agent merged by mistake.
- The UI is being built by Claude Code, working from section 9 of the plan and the same rules. The pull request for step U1 had CI, but it was merged before the reviewer rules or CodeRabbit had been run on it. Claude Code has since applied the three rules to U1 and to each later step. Cursor reviewed U2 to U7 as well, and its findings were fixed.
- What the agent did, and the columns still to fill in: [`docs/AI-LOG.md`](docs/AI-LOG.md).

## Limitations

- The reference is the ECB rate for one working day, fetched through Frankfurter and cached for 15 minutes. It is not a live market price, and the cache is local to the process.
- There is no persistence, authentication or deployment. The UI in `ui/` checks single quotes, not batches.
- `GET /rates/cross` still rounds to scale 6, so a very small rate such as IDR/USD shows only two significant digits there.
- The anomaly script scores one published observation per working day. The z-score includes that day, so a single shock is pulled toward the middle. The saved 90-day EURGBP window flags nothing at the default threshold of 3. A Monday return uses Friday's rate and is not divided by the number of calendar days.
- The script accepts the 30 currencies Frankfurter v1 published on 2 Dec 2026. A code outside that list is rejected before the request. The service still accepts any ISO 4217 code.
- A quote check always uses the euro book, including for a pair that does not contain EUR. `GET /rates/latest` is the call that takes another base.
- Reference age is calendar days on the UTC clock. Weekends count. Under the default of 4 days, Friday's rate is still inside the limit on the following Tuesday and outside it on Wednesday.
- The client and the script call Frankfurter v1. A live response from that host carried a deprecation link to v2. The general v2 book includes codes that are not ISO 4217, which this service rejects, so it has stayed on v1. On 2 Dec 2026 the two versions also disagreed on GBP for that day: 0.83385 on v1 and 0.83471 on v2.
- Upstream failures become a 502 whose body is only `Reference rates are unavailable`. The upstream payload is not copied into the response.

## Data

Reference rates from the [Frankfurter API](https://frankfurter.dev), which publishes ECB data. The default base URL is `https://api.frankfurter.dev/v1`.
