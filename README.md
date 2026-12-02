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

<!-- M4: curl examples go here -->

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
