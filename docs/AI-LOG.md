# AI log

How the Cursor agent and the AI reviewers were used on each milestone. The agent drafts the first two columns; I fill in the rest myself. Keep it honest: this is the evidence for "how do you keep quality high while using AI?"

| Milestone | What the agent did | Agent's notes and doubts | What I changed or rejected | Reviewer findings (Cursor reviewers, CodeRabbit, CI) | Time taken |
|---|---|---|---|---|---|
| M1 | | | | | |
| M2 | | | | | |
| M3 | | | | | |
| M4 | | | | | |
| M5 | | | | | |
| M6 | | | | | |
| M7 | | | | | |

## Draft entries from the agent

<!-- The agent appends a short draft per milestone below; I move what's true into the table. -->

### M1 draft

**What I did**

- Added the quality-gate plugins to `pom.xml`. Versions are in `<properties>`, taken from Maven Central release metadata on 2 Dec 2026: Spotless 3.12.0, google-java-format 2.0.0, JaCoCo 0.8.16, SpotBugs Maven plugin 4.10.5.0, FindSecBugs 1.14.0, PIT 1.30.2, pitest-junit5-plugin 1.2.3, ArchUnit JUnit 5 1.5.1. None are SNAPSHOT or milestone versions.
- Spotless formats Java with google-java-format, and `check` is bound to `verify`.
- JaCoCo `prepare-agent` stays on its default `initialize` phase. `report` and `check` run at `verify`. The check is a bundle rule: 80% lines and 70% branches. It excludes `**/*Application.class`.
- SpotBugs `check` runs at `verify` with effort Max, threshold Medium, and the FindSecBugs plugin.
- PIT targets `io.github.guyk.fxcheck.domain.*` with mutation threshold 70 and the JUnit 5 plugin on the plugin classpath. It has no execution, so `verify` does not run it.
- `archunit-junit5` is a test dependency only. No ArchUnit test (that is M2) and no new application code.
- `spotless:apply` rewrote the two generated Java files from the Initializr tab indent to google-java-format.
- `./mvnw -B verify` passed: the context test, Spotless, JaCoCo ("All coverage checks have been met", 0 classes after the exclusion) and SpotBugs (0 bugs, FindSecBugs plugin enabled).

**Decisions**

- The exclusion is a JaCoCo class-file pattern on the check goal. A rule-level `*Application` matches element names and would not remove the class from the bundle ratio, and `*Application.class` does not match a class nested in a package.
- `prepare-agent` is not bound to `verify`. The agent has to be attached before the tests.
- Left `java.version` at 25. That matches the plan, AGENTS.md and CI.

**Doubts**

- FindSecBugs 1.14.0 was compiled against SpotBugs 4.8.6. On this build it loaded under SpotBugs 4.10.5 (`Plugin id='com.h3xstream.findsecbugs' enabled='true'`) and reported nothing, which is all this project can show. I have not seen its detectors fire. A custom taint config is a known crash on newer SpotBugs (`IO.close` was removed); this build does not set one.
- The only main class is excluded, so the check analyses 0 classes. JaCoCo treats an empty counter as a covered ratio of 1.0, and the gate passes. The HTML report still includes `FxSanityCheckerApplication` at 1 of 3 lines (33%). I did not also exclude it from the report, and I did not add a class just to give the ratio something to measure. Once `domain` exists, the bundle check will count those classes.
- google-java-format 2.0 applies small non-whitespace cleanups by default. I left that on.
- An explicit `mutationCoverage` run fails today with "No mutations found", because nothing matches `io.github.guyk.fxcheck.domain.*`. CI already skips PIT until that package exists. I did not set `failWhenNoMutations` to false.

## Takeaways (for the interview)

- Where the agent saved the most time:
- Where it needed a tighter spec or got things wrong:
- What the gates or reviewers caught that I might have missed:
- What I'd change for a team setting:
