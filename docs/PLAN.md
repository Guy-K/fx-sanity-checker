# FX Rate Sanity Checker: build plan

A small Java 25 / Spring Boot service that checks FX quotes against ECB reference rates, built with Cursor's agent inside guardrails: tests first, google-java-format, coverage and mutation gates, static analysis, security scanning and AI reviewers on every pull request. Built in about a day for the BNY interview (Thu 3 Dec 2026), so the interview story is **how it was built**, not the app.

This file is the source of truth for the Cursor agent. Work one milestone at a time, in order.

## 1. Scope

**In scope**
- Fetch ECB reference rates from the Frankfurter API (free, no key, ECB data).
- Calculate cross rates (e.g. GBP/JPY through EUR).
- Check a submitted quote (pair, bid, ask, timestamp) against the reference rate and return PASS, WARN or FAIL with reasons.
- A small Python script that flags unusual daily moves in a pair's recent history.
- Quality gates in CI, AI reviewers on pull requests, an honest AI log.

**Out of scope**
- Persistence, authentication, live market data, deployment. A UI was out of scope for M1 to M7 and is now planned in section 9.
- Anything that pretends ECB daily reference rates are live prices. They are published once per working day (around 16:00 CET), so the checker is a sanity check, not a pricing engine. Say so in the README.

## 2. Decisions

| Area | Choice | Why |
|---|---|---|
| Starting template | Spring Initializr (start.spring.io): Maven, Java 25, latest GA Spring Boot 4.x | Standard, quick, what BNY-style teams use |
| Build | **Maven** with the Maven wrapper (`./mvnw`) | Used at ION and on the CV; simplest for Spring Boot |
| Language features | Records, sealed interfaces, pattern-matching `switch`, `java.time` with an injected `Clock`, `BigDecimal` for rates | Modern Java, testable, correct money maths |
| Formatting | **google-java-format** through the Spotless Maven plugin; `spotless:check` fails the build | One formatter, enforced in CI and a pre-commit hook |
| Tests | JUnit 5, AssertJ, Mockito, `MockRestServiceServer`, `@WebMvcTest` | All from `spring-boot-starter-test`; no network in tests |
| Coverage gate | JaCoCo: 80% lines, 70% branches | Fails the build below the line |
| Test strength | PIT mutation testing on the domain package, 70% mutation score | Shows the AI-written tests actually catch bugs |
| Static analysis | SpotBugs with the FindSecBugs plugin | Bug patterns and security issues at build time |
| Architecture | ArchUnit test: `domain` has no Spring or web imports | Keeps the core clean and AI changes in bounds |
| Python | Python 3.12, stdlib only, `ruff` (lint and format) and `pytest` | Small, honest Python exposure |
| CI | GitHub Actions: `./mvnw verify`, mutation run, Python checks, report artefacts | Every PR is gated |
| Security scanning | GitHub CodeQL (default setup), Dependabot, dependency review on PRs | Free for public repos |
| AI reviewers | Cursor reviewer rules (security, tests, quality) before each PR; CodeRabbit on each PR | AI writes, AI reviews, deterministic gates decide, I approve |

Plugin and library versions: use the latest stable release from Maven Central for each plugin, held in `<properties>`. Never use SNAPSHOT or milestone versions.

## 3. Set-up (Guy, about 30 to 45 minutes, before any agent work)

1. **Java 25**: `java -version` should show 25. If not: `brew install --cask temurin@25`.
2. **Cursor**: subscribe (Pro is enough), install, sign in. Settings: Agent mode, a strong model for planning (e.g. Claude Sonnet or GPT class), Auto for small edits.
3. **Generate the project** at start.spring.io:
   - Project: Maven. Language: Java. Spring Boot: latest GA 4.x (not SNAPSHOT or M).
   - Group: `io.github.guyk`. Artifact: `fx-sanity-checker`. Package name: `io.github.guyk.fxcheck`. Packaging: Jar. Java: 25.
   - Dependencies: **Spring Web**, **Validation**, **Spring Boot Actuator**.
   - Generate, unzip, then copy everything from this kit into the project root (keep the folder structure: `AGENTS.md`, `.cursor/`, `.github/`, `.githooks/`, `docs/`, `.coderabbit.yaml`, `.editorconfig`). Replace the generated `README.md` with the kit's.
4. **GitHub**: create a **public** repo `fx-sanity-checker`, then:
   ```bash
   git init -b main && git add . && git commit -m "chore: initial Spring Boot project and agent kit"
   git remote add origin https://github.com/Guy-K/fx-sanity-checker.git && git push -u origin main
   git config core.hooksPath .githooks && chmod +x .githooks/pre-commit
   ```
5. **Repo settings** (GitHub web):
   - Settings > Code security: enable **Dependabot alerts**, **Dependabot security updates** and **CodeQL** (Default setup; languages Java and Python).
   - Settings > Branches: protect `main`: require a pull request and the `CI / java` check. (Optional but makes the story stronger.)
6. **CodeRabbit**: sign in at coderabbit.ai with GitHub and install the app on this repo only. Public repos are free. A repo with fewer than 10 stars gets **manual** reviews: comment `@coderabbitai review` on the PR.
7. Open the folder in Cursor. Check the rules load: Cursor Settings > Rules should list the `.cursor/rules` files, and `AGENTS.md` is read automatically.

## 4. The loop for every milestone

1. `git switch -c m<N>-<slug>` (the agent can do this).
2. In a **new** Cursor Agent chat, paste the milestone prompt below.
3. The agent writes tests first, then code, runs `./mvnw spotless:apply` and `./mvnw -B verify` until green, and appends a draft entry to `docs/AI-LOG.md`.
4. **Review the diff yourself** in Cursor's diff view. Reject or edit anything you don't understand.
5. In a **new** chat, run the reviewers on the branch: `@review-security`, then `@review-tests`, then `@review-quality`, each with "Review this branch against main". Ask the agent to fix the findings you agree with.
6. Commit, push, open the PR (template asks what the AI did). Comment `@coderabbitai review`. Fix or answer its comments.
7. Merge when CI is green. Add your own line to `docs/AI-LOG.md`: what you changed, what the reviewers caught.

## 5. Milestones

Times are rough. **Cut line:** M1 to M4 plus M7 is the interview version (about 5 hours). M5 and M6 are stretch.

### M1. Build tooling and quality gates (45 min)

Goal: an empty project that already fails the build on bad formatting, low coverage or SpotBugs findings.

Prompt:
> Read AGENTS.md and docs/PLAN.md. Do milestone M1 only. Update pom.xml: add Spotless (google-java-format, `check` bound to verify), JaCoCo (prepare-agent, report, and a `check` at verify with 80% line and 70% branch coverage on the bundle, excluding the `*Application` class), SpotBugs with the FindSecBugs plugin (`check` at verify, effort Max, threshold Medium), and PIT (`pitest-maven` with `pitest-junit5-plugin`, target classes `io.github.guyk.fxcheck.domain.*`, mutation threshold 70, not bound to any phase). Add `archunit-junit5` as a test dependency. Use the latest stable versions from Maven Central and keep them in `<properties>`. Run `./mvnw spotless:apply` and `./mvnw -B verify`; it must pass. Don't add application code. Then append a draft M1 entry to docs/AI-LOG.md.

Done when: `./mvnw -B verify` passes locally and in CI; a deliberately mis-formatted file makes it fail.

### M2. Domain model and quote rules, tests first (90 min)

Goal: pure Java core in `io.github.guyk.fxcheck.domain`, no Spring imports.

Types:
- `CurrencyPair(Currency base, Currency quote)`: `parse("EURUSD")` and `parse("EUR/USD")`; rejects same-currency pairs and unknown ISO 4217 codes (use `java.util.Currency`).
- `Quote(CurrencyPair pair, BigDecimal bid, BigDecimal ask, Instant timestamp)`.
- `ReferenceRates(Currency base, LocalDate date, Map<Currency, BigDecimal> rates)` with `BigDecimal crossRate(Currency from, Currency to)`:
  - from is base: `rates[to]`; to is base: `1 / rates[from]`; otherwise `rates[to] / rates[from]`.
  - `MathContext.DECIMAL64` for division, result scale 6, `RoundingMode.HALF_EVEN`. Unknown currency throws a domain exception.
- `QuoteCheckPolicy(int maxSpreadBps, int maxDeviationBps, Duration maxQuoteAge, int maxReferenceAgeDays)`. Defaults: 20, 100, 5 minutes, 4.
- `QuoteChecker` (needs a `Clock`): `QuoteCheckResult check(Quote quote, ReferenceRates reference)`.
- `QuoteCheckResult(Status status, List<Finding> findings, BigDecimal mid, BigDecimal referenceRate, BigDecimal spreadBps, BigDecimal deviationBps)`; `Status` is `PASS`, `WARN`, `FAIL` (worst finding wins); `Finding(Code code, Severity severity, String message)`.

Rules:

| Code | Condition | Severity |
|---|---|---|
| `NON_POSITIVE_PRICE` | bid or ask is zero or negative | FAIL |
| `CROSSED_OR_LOCKED` | ask <= bid | FAIL |
| `SPREAD_TOO_WIDE` | (ask - bid) / mid x 10,000 > maxSpreadBps | WARN |
| `DEVIATION_TOO_LARGE` | abs(mid - ref) / ref x 10,000 > maxDeviationBps | FAIL |
| `STALE_QUOTE` | now - timestamp > maxQuoteAge | WARN |
| `FUTURE_QUOTE` | timestamp more than 5 seconds after now | FAIL |
| `STALE_REFERENCE` | today - reference date > maxReferenceAgeDays | WARN |

Mid = (bid + ask) / 2. If a FAIL rule makes later maths meaningless (e.g. non-positive prices), skip it rather than throw.

Prompt:
> Read AGENTS.md and docs/PLAN.md. Do milestone M2 only. Write the tests first (JUnit 5, AssertJ, parameterised tests for the rules table, a fixed Clock), show me the test list, then implement until they pass. Cover the edge cases: same-currency pair, lower-case input, unknown currency, cross rate where from or to is the base, rounding, each rule on and just inside its threshold, several findings at once, PASS with no findings. Add the ArchUnit test that `..domain..` depends on no `org.springframework..` classes. Run spotless:apply and verify; coverage and SpotBugs must pass. Then run PIT (`./mvnw -B org.pitest:pitest-maven:mutationCoverage`) and add tests for surviving mutants until the score is at least 70%. Append a draft M2 entry to docs/AI-LOG.md.

### M3. Reference rate client (60 min)

Goal: `ReferenceRateProvider` interface in `domain`; `FrankfurterRateProvider` in `io.github.guyk.fxcheck.rates`.

- Spring `RestClient`, base URL from `fxcheck.frankfurter.base-url` (default `https://api.frankfurter.dev/v1`; check the current URL and response shape at frankfurter.dev first). Connect timeout 2 s, read timeout 5 s.
- `latest(Currency base)` maps the JSON to `ReferenceRates`. Cache per base for 15 minutes using the injected `Clock` (a small in-memory map; no new dependency).
- Upstream errors and timeouts become a `ReferenceRatesUnavailableException`.
- The base URL comes from configuration only, never from a request (no SSRF).
- Tests: `MockRestServiceServer` with JSON fixtures in `src/test/resources/frankfurter/` (save one real response once with curl). No network calls in tests.

Prompt:
> Read AGENTS.md and docs/PLAN.md. Do milestone M3 only. First fetch one real response from the Frankfurter latest endpoint with curl and save it as a test fixture. Tests first with MockRestServiceServer: success, cache hit within 15 minutes, cache expiry after 15 minutes (fixed Clock), 5xx, timeout, malformed JSON, missing currency. Implement, run spotless:apply and verify, keep PIT at 70% or more. Append a draft M3 entry to docs/AI-LOG.md.

### M4. REST API (60 min)

Endpoints under `/api/v1`:
- `GET /rates/latest?base=EUR`
- `GET /rates/cross?from=GBP&to=JPY`
- `POST /quotes/check` with `{ "pair": "EURUSD", "bid": 1.0841, "ask": 1.0843, "timestamp": "2026-12-02T10:15:30Z" }`, returning the `QuoteCheckResult` as JSON.

Requirements: Bean Validation on request records; errors as RFC 9457 `ProblemDetail` from one `@RestControllerAdvice` (400 for bad input, 502 when reference rates are unavailable), with no stack traces or internal detail in responses. Actuator exposes `health` only. Policy values in `application.yml` under `fxcheck.policy.*`, bound to a `@ConfigurationProperties` record.

Prompt:
> Read AGENTS.md and docs/PLAN.md. Do milestone M4 only. Tests first with @WebMvcTest and a mocked ReferenceRateProvider: happy paths, each validation error, the 502 path, and that error bodies are ProblemDetail without internal detail. Then one @SpringBootTest smoke test that the context starts with the provider mocked. Implement, run spotless:apply and verify. Add curl examples to the README's "Try it" section. Append a draft M4 entry to docs/AI-LOG.md.

### M5. Hardening (stretch, 45 min)

> Read AGENTS.md and docs/PLAN.md. Do milestone M5 only: add `POST /api/v1/quotes/check-batch` (max 100 quotes, 400 above that), per-pair policy overrides in configuration, and structured logging of each check result (no full request bodies). Tests first; keep every gate green. Append a draft M5 entry to docs/AI-LOG.md.

### M6. Python anomaly script (stretch, 45 min)

Goal: `analysis/fx_anomalies.py`, stdlib only (`urllib`, `json`, `statistics`, `argparse`).

- `python -m fx_anomalies --pair EURGBP --days 90` fetches the Frankfurter time series, computes daily log returns and prints days where |z-score| > 3 (threshold configurable).
- `analysis/pyproject.toml` with ruff and pytest settings; tests in `analysis/tests/` with a JSON fixture, no network.

Prompt:
> Read AGENTS.md and docs/PLAN.md. Do milestone M6 only, in analysis/. Tests first with pytest and a saved fixture. Keep the fetch, the maths and the output in separate functions so the maths is tested without I/O. Run `ruff check analysis`, `ruff format analysis` and `pytest analysis`. Append a draft M6 entry to docs/AI-LOG.md.

### M7. README, AI log and demo (30 min, Guy leads)

> Read AGENTS.md and docs/PLAN.md. Do milestone M7 only: finish README.md from the template (what it does, how to run, endpoints with curl examples, quality gates and how to run each one, limitations). Tidy docs/AI-LOG.md drafts into the table format but don't invent anything: leave my "What I changed" and "Reviewer findings" columns for me to fill in.

Then you: fill in your columns honestly, tag `v0.1.0`, and rehearse the story below.

## 6. Time plan

| When | What |
|---|---|
| Tue evening | Set-up (section 3), M1 |
| Wed morning | M2, M3 |
| Wed afternoon | M4, M7; M5 or M6 only if time allows |
| Wed evening | Fill in the AI log; draft the two-minute story |
| Thu morning | Rehearse; push the final state; keep the repo link ready |

## 7. The two-minute interview story

1. **What:** "This week I built a small FX quote sanity checker in Java 25 and Spring Boot, to try Cursor's agent on a Java codebase with proper guardrails."
2. **How AI was used:** a rules file and a milestone plan the agent works from; tests first; the agent runs the build itself.
3. **How quality was kept:** google-java-format, JaCoCo and PIT mutation gates (mutation testing checks the AI's tests actually catch bugs), SpotBugs and FindSecBugs, CodeQL, then AI reviewers (my own security, test and quality review rules in Cursor, plus CodeRabbit on each PR), and I approve every merge.
4. **One concrete catch:** pick a real example from the AI log (something the agent got wrong, or a reviewer caught).
5. **What I learned / would do next:** e.g. where the agent saved time, where it needed tight specs, what you'd change for a team.

Keep it honest: it's a one-day personal project, not production.

## 8. Notes and risks

- **Frankfurter down or changed:** tests use fixtures, so the build never depends on it; the demo can fall back to the tests.
- **Spring Boot 4 differences from 3.x** (e.g. Jackson 3): let the agent follow what Initializr generates rather than older examples.
- **Costs:** Cursor Pro for a month; CodeRabbit, CodeQL, Dependabot and GitHub Actions are free on a public repo. The optional Claude reviewer in `docs/optional/` needs an Anthropic API key.

## 9. UI

Added on 25 Dec 2026, after the interview version. The loop in section 4 applies: one step at a time, tests first, one pull request per step, and Guy merges before the next step starts.

**In scope**
- Phase 1 (U1 to U4): one page that checks a single quote and offers everything the API does, which is the quote check, the cross rate and the latest rates.
- Phase 2 (U5 and U6): a page with all rates for a chosen day.
- Two extras: each figure shown against its limit, and a CSV download of a day's rates.

**Later, not now:** a history of checks, batch checks in the UI, day-on-day changes and charts.

| Area | Choice | Why |
|---|---|---|
| Stack | React 19, TypeScript 7, Vite 8, on Node 22.22.2+, 24.15+ or 26+ (CI runs 22.22.2 and 26) | Widely used, with strong testing tools |
| Location | `ui/` in this repo, packaged into the Spring Boot jar from U4 | One thing to run, one origin, so no CORS |
| Formatting and lint | Biome, with its accessibility, React and test rules, plus its two unhandled-promise rules; warnings fail the build. Runs in CI and in the pre-commit hook | One tool. typescript-eslint 8.77 does not accept TypeScript 7 |
| Types | `strict`, plus `noUncheckedIndexedAccess` and `exactOptionalPropertyTypes` | Missing rates and null figures must be handled |
| Tests | Vitest, Testing Library, jsdom; `fetch` throws unless a test stubs it | No network in tests |
| Coverage gate | 80% lines, 70% branches, nothing excluded | The JaCoCo limits |
| Data and routing | TanStack Query (from U2), React Router (from U6), Zod (from U2) | Caching and retries, two pages, checked input and responses |
| Test strength | Stryker at 70% on the UI's logic, which is every `.ts` file in `ui/src` (from U2) | The PIT limit |
| Browser tests | Playwright with axe accessibility checks (from U3), with a stand-in for Frankfurter | A real browser, still no outside network |
| Styling | Plain CSS, light and dark | No extra dependency |
| Screen sizes | Every function works from 320 px wide up. No sideways scrolling, and every control is at least 44 px each way | Guy asked for this on 25 Dec 2026. The browser tests run each page on a desktop, a phone and a 320 px screen. Layout tests go through ten widths and larger text, and compare positions: nothing cut off, overlapping, or out of line with its neighbour |

Dependencies are added in the step that first uses them, at exact versions.

| Step | Goal | Done when |
|---|---|---|
| U1 | Tooling: an empty app with every check above that applies to it, a CI job and Dependabot | `npm run verify` passes locally and in CI, and a deliberate formatting, lint, type or coverage fault makes it fail |
| U2 | API layer: typed calls to the three endpoints | Every success and error body the API can return is tested against saved responses |
| U3 | Quote check: form, result with all findings, and the reference rate for the pair | Each finding, field error and the 502 case is shown and tested; a price that is not a number, or has more than 15 significant digits, is stopped in the form |
| U4 | Latest rates table; the UI is packaged into the jar | Phase 1 passes end to end against the packaged app |
| U5 | Back end: rates for a date and base, for example `GET /api/v1/rates/daily?date=2026-12-18&base=EUR` | `./mvnw -B verify` and PIT pass; dates before 4 Jan 1999 and in the future are 400 |
| U6 | Rates-by-day page, with the CSV download | Phase 2 passes end to end |
| U7 | Limits display, after M5's per-pair limits | Each figure is shown against the limit that applied to it |
| U8 | Review of the finished pages on a phone and a desktop (added on 27 Dec 2026) | The faults it found are fixed and tested, and Guy has chosen between the options where there was more than one |
| U9 | Layout tests for every page, at ten widths and with larger text (added on 29 Dec 2026) | They run in the `e2e` CI job, each kind of mistake is shown to make them fail, and the faults they found are fixed |

ECB rates are not published at weekends or on TARGET holidays. Frankfurter answers such a date with the last published day and that day's date, so the page must show both dates.
