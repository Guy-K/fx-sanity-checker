# Agent instructions: FX Rate Sanity Checker

Java 25, Spring Boot 4.x, Maven wrapper. Package root `io.github.guyk.fxcheck`. The UI is in `ui/`: React, TypeScript, Vite. The plan is `docs/PLAN.md`; it is the source of truth.

## How to work

- Do **one milestone at a time** from `docs/PLAN.md`, only the one I name. Don't start the next one.
- Work on a branch named `m<N>-<slug>`, never on `main`.
- **Tests first.** For domain code, write the tests, show me the list, then implement.
- After every change: `./mvnw spotless:apply`, then `./mvnw -B verify`. Fix failures until it's green before you say a milestone is done. For domain changes, also run `./mvnw -B org.pitest:pitest-maven:mutationCoverage`.
- For UI changes, in `ui/`: `npm run format`, then `npm run verify`, until it's green. Also run `npm run mutation` when a `.ts` file in `ui/src` changed, and `npm run e2e` when a page changed. Every page must work on a phone. Work on the U-steps in `docs/PLAN.md` section 9 the same way as milestones, tests first.
- Small commits with Conventional Commit messages (`feat:`, `test:`, `fix:`, `chore:`, `docs:`).
- At the end of a milestone, append a **draft** entry to `docs/AI-LOG.md`: what you did, decisions you made, anything you were unsure about. Never fill in my columns.

## Never, without asking me first

- Lower a threshold, disable or skip a check or test, add `@SuppressWarnings`, `@SuppressFBWarnings`, `@Disabled`, or exclusions to Spotless, JaCoCo, SpotBugs, PIT or ArchUnit. In `ui/`, the same goes for Biome, TypeScript, coverage and Stryker settings, `biome-ignore`, `@ts-ignore`, `@ts-expect-error` and `any`.
- Add a dependency or plugin that `docs/PLAN.md` doesn't list.
- Change `.github/`, `.cursor/`, `.coderabbit.yaml`, `.githooks/` or `AGENTS.md`.
- Use Lombok, SNAPSHOT or milestone versions.
- Make network calls in tests.

## Security

- No secrets, tokens or real credentials anywhere in the repo.
- Validate all input at the API boundary; reject unknown currencies.
- Outbound URLs come from configuration only, never from a request.
- Error responses are `ProblemDetail` without stack traces, class names or upstream payloads.
- Set timeouts on every outbound HTTP call; cap list sizes in requests.
