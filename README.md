# FX Rate Sanity Checker

A small Java 25 / Spring Boot service that checks FX quotes against European Central Bank reference rates, plus a short Python script that flags unusual daily moves. Built in a day with Cursor's agent inside strict quality gates; see [How it was built](#how-it-was-built).

> Personal learning project, not production software. ECB reference rates are published once per working day, so this is a sanity check, not a pricing engine.

## What it does

- `GET /api/v1/rates/latest?base=EUR`: latest ECB reference rates.
- `GET /api/v1/rates/cross?from=GBP&to=JPY`: cross rate through EUR.
- `POST /api/v1/quotes/check`: checks a bid/ask quote and returns PASS, WARN or FAIL with reasons (crossed prices, wide spread, deviation from reference, stale quote or reference).

## Run it

Requires Java 25.

```bash
./mvnw spring-boot:run
```

## Try it

Start the service with `./mvnw spring-boot:run` (port 8080). Reference rates come from Frankfurter, so these calls need the network. The build does not.

```bash
curl -s 'http://localhost:8080/api/v1/rates/latest?base=EUR'

curl -s 'http://localhost:8080/api/v1/rates/cross?from=GBP&to=JPY'

curl -s -X POST http://localhost:8080/api/v1/quotes/check \
  -H 'content-type: application/json' \
  -d '{"pair":"EURUSD","bid":1.0841,"ask":1.0843,"timestamp":"2026-12-02T10:15:30Z"}'
```

Use a timestamp from the last five minutes. An older one is `WARN` with `STALE_QUOTE`. The cross rate and the quote check both go through the euro book. ECB rates are published once per working day, so this is a sanity check, not a live price.

A bad currency is a problem detail:

```bash
curl -s -i 'http://localhost:8080/api/v1/rates/latest?base=QQQ'
```

Health, and nothing else under Actuator:

```bash
curl -s http://localhost:8080/actuator/health
```

## Quality gates

| Gate | Tool | Run locally |
|---|---|---|
| Formatting | google-java-format via Spotless | `./mvnw spotless:check` (fix: `spotless:apply`) |
| Tests and coverage | JUnit 5, AssertJ, JaCoCo (80% lines, 70% branches) | `./mvnw verify` |
| Test strength | PIT mutation testing (70% on domain) | `./mvnw org.pitest:pitest-maven:mutationCoverage` |
| Bugs and security patterns | SpotBugs + FindSecBugs | `./mvnw verify` |
| Architecture | ArchUnit (domain has no Spring imports) | `./mvnw verify` |
| Code scanning | GitHub CodeQL | on every push |
| Dependencies | Dependabot, dependency review | on every PR |
| Python | ruff, pytest | `ruff check analysis && pytest analysis` |

## How it was built

- Cursor's agent worked from [`AGENTS.md`](AGENTS.md), project rules in `.cursor/rules/` and a milestone plan in [`docs/PLAN.md`](docs/PLAN.md), writing tests first.
- Each milestone went through three Cursor reviewer rules (security, tests, quality), CodeRabbit on the pull request, and CI, before I reviewed and merged it.
- What the agent did, what I changed and what the reviewers caught: [`docs/AI-LOG.md`](docs/AI-LOG.md).

## Limitations

<!-- M7 -->

## Data

Reference rates from the [Frankfurter API](https://frankfurter.dev), which publishes ECB data.
