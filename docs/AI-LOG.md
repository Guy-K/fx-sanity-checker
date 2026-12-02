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

### M2 draft

**What I did**

- Wrote the domain tests first (JUnit 5, AssertJ, a parameterised rules table, `Clock.fixed` at 2026-06-15T10:15:30Z UTC), then the pure Java types in `io.github.guyk.fxcheck.domain`. No Spring imports. `DomainArchitectureTest` locks `..domain..` off `org.springframework..`.
- `CurrencyPair.parse` accepts `EURUSD` and `EUR/USD`, ignoring case. It rejects a blank value, any other shape, the same currency twice, and an unknown ISO 4217 code.
- `ReferenceRates.crossRate` returns the stored rate when `from` is the base, the reciprocal when `to` is the base, and `rates[to] / rates[from]` otherwise. Division uses `MathContext.DECIMAL64`. The result is scale 6, half-even. A currency that is not the base and not in the map throws `UnknownCurrencyException`.
- `QuoteChecker` takes a `Clock` and a `QuoteCheckPolicy` (defaults 20 bps, 100 bps, 5 minutes, 4 days). Rules use a strict `>` against the limit, so a value exactly on the threshold passes. The 5-second future allowance is fixed, as the plan states it. Non-positive bid or ask skips spread and deviation and leaves those result fields null. Status is the worst finding.
- `./mvnw spotless:apply` then `./mvnw -B verify`: 110 tests, Spotless clean, JaCoCo domain lines 150/150 and branches 50/51, SpotBugs 0 bugs with FindSecBugs loaded. The bundle check excludes `*Application` and passed.
- PIT on `io.github.guyk.fxcheck.domain.*`: 46 mutations, 46 killed, score 100%. The first run was 45/46. The survivor was `indexOf('/') < 0` widened to `<= 0` in `CurrencyPair.parse`. `"/EURUS"` is now asserted to be a format error, which kills it.

**Decisions**

- Two exception types, both extending `DomainException`: `InvalidCurrencyPairException` for parse and the same-currency constructor, `UnknownCurrencyException` for a missing cross-rate currency. Unknown ISO codes keep the `IllegalArgumentException` from `Currency.getInstance` as the cause.
- `crossRate(base, base)` throws. The base is not stored in the map, and the plan's formula looks it up. I did not special-case an identity rate of 1.
- Parse does not trim. `"EURUSD "` is a format error. `"0.00"` is not a positive price: the check uses `signum`, so a zero with a non-zero scale still fails.
- Comparison values for spread and deviation are not rounded before the `>` test. The stored bps figures keep the `DECIMAL64` result. Cross rates are the only numbers forced to scale 6.
- "Today" is `LocalDate.now(clock)`, so the clock's zone chooses the calendar day. Reference age is calendar days. Friday 12 June 2026 checked on Tuesday 16 June is 4 days and passes the default limit; Wednesday 17 June is 5 days and warns. Weekends are not skipped.
- Findings are listed in the plan's rule order. A crossed market still has its spread computed; a negative spread is not "too wide".
- `QuoteCheckPolicy` rejects a null age and allows zero. It does not reject a negative limit. Nothing in the plan asked for that validation, and the limits will be bound from configuration in M4.

**Doubts**

- The plan's "more than" is why a quote exactly 5 minutes old, exactly 5 seconds ahead, a spread of exactly 20 bps and a deviation of exactly 100 bps all pass. Worth a look if you wanted `>=`.
- The 5-second future allowance is not a policy field. M4's `fxcheck.policy.*` will not move it unless we add one.
- `crossRate(EUR, EUR)` throwing may surprise a caller who expects 1. The pair type already forbids that shape, so the checker never asks for it.
- JaCoCo's one missed branch is the default arm javac emits for the exhaustive `switch` on `Finding.Severity` in `worst`. I left it. Covering it would mean a dummy arm or a suppression, and the bundle is still at 98% branches.
- PIT's default mutators do not rewrite `MathContext.DECIMAL64`, the scale `6`, or `RoundingMode.HALF_EVEN`. The half-even cases lock those by value anyway: `1.2345665` becomes `1.234566`, `1.2345675` becomes `1.234568`, and `2.0000005 / 1` becomes `2.000000` (half-up would be `2.000001`).

**CodeRabbit on the PR, and what I changed**

- Accepted: a negative stored rate makes deviation negative, so `> 100` never fires and a bad quote can PASS. Zero divides and throws `ArithmeticException`. The constructor now rejects a zero or negative rate with `InvalidReferenceRateException`. A follow-up review pointed out that skipping deviation when a positive rate rounds to scale-6 zero (`0.0000004`) lets a quote of about 1.10 PASS. `crossRate` now throws the same exception when the scaled result is not positive, including a reciprocal of `2000000`. `0.0000006` still returns `0.000001`. I did not add a finding code; the rules table has none for this.
- Left, and you confirmed it: `crossRate(base, base)` still throws. The plan's formula looks up `rates[to]` when `from` is the base, and the base is not in the map. A quote never asks for that pair. I removed the javadoc line that said the base rate is 1, which was what suggested returning one.
- Left, and you confirmed it: mid, spread and deviation stay on `MathContext.DECIMAL64`, whose rounding mode is already half-even. The plan fixes scale 6 only for the cross rate. `.coderabbit.yaml` asks for an explicit scale on domain rates and prices, but rounding the mid before the threshold comparison would move the exact 20 bps and 100 bps cases.
- Left, and you confirmed it: a missing currency and a cross rate that rounds to zero still throw out of `check` (`UnknownCurrencyException`, `InvalidReferenceRateException`). CodeRabbit asked to fold those into the findings so a crossed market and the time checks on the same quote would still come back. The rules table has no code for invalid reference data, and the plan says an unknown currency throws a domain exception. A later batch caller catches per quote.
- After the follow-up: `./mvnw -B verify` 113 tests, domain lines 162/162, branches 56/57, SpotBugs 0. PIT 50/50 killed. The missed branch is still the synthetic default on the severity switch.

### M3 draft

**What I did**

- Curled `https://api.frankfurter.dev/v1/latest` once, at 12:57 GMT on 2 Dec 2026. The body is `src/test/resources/frankfurter/latest-eur.json` (440 bytes, no trailing newline): base EUR, date 2026-12-01, 29 rates. It matches the sample you pasted, including USD 1.0907 and GBP 0.83543. Tests replay that file through `MockRestServiceServer`. The suite does not call Frankfurter.
- Yes, keep that sample. It is the fixture. The build never needs the network, which is what the plan already requires when Frankfurter is down or has changed.
- `ReferenceRateProvider` is in `domain`. `FrankfurterRateProvider` is in `rates`. `fxcheck.frankfurter.base-url` defaults to `https://api.frankfurter.dev/v1` on `FrankfurterProperties` and in `application.yaml`. The currency only fills the `from` query parameter. The host comes from that setting.
- Connect timeout 2 seconds on `java.net.http.HttpClient`, read timeout 5 seconds on `JdkClientHttpRequestFactory`. JSON numbers are read as `BigDecimal`, so 0.83543 and 1.555 stay exact.
- The cache is an in-memory map keyed by base, timed with the injected `Clock`. An entry is fresh while it is younger than 15 minutes. At exactly 15 minutes it is fetched again. A failed call is not stored. EUR and USD are stored separately.
- HTTP errors, timeouts, malformed JSON, a missing or unknown currency, a base that does not match the request, a bad date, and a rate that is not positive become `ReferenceRatesUnavailableException`. The message is always `Reference rates are unavailable` and does not include the upstream body.
- `./mvnw spotless:apply`, then `./mvnw -B verify`: 137 tests, JaCoCo lines 241/243 and branches 78/79. The check excludes `*Application`. The other miss is still the synthetic switch arm in `QuoteChecker`. SpotBugs 0 bugs. PIT on `io.github.guyk.fxcheck.domain.*`: 50 mutations, 50 killed, 100%.

**Decisions**

- The new exception does not extend `DomainException`. That type is the client-error family. M4 can map this one to 502 without also mapping a bad pair to 502.
- The provider is final. SpotBugs `CT_CONSTRUCTOR_THROW` fired on `requireNonNull` in the constructor. Domain types are records, so they are already final and did not trip it. Making this class final clears the bug. I did not suppress it.
- Freshness is `fetchedAt.plus(15 minutes).isAfter(now)`. The hit test advances to 15 minutes minus 1 nanosecond. The expiry test advances to exactly 15 minutes, then checks that the new entry is cached.
- The query parameter is `from`. A live `?from=GBP` came back with base GBP. `?base=GBP` also worked. I kept `from` because that is the parameter on the latest endpoint.
- A base URL whose scheme is not http or https is rejected when the property is built. The URL is still not taken from a request.
- Currency codes are upper-cased before `Currency.getInstance`. A lower-case `base` and rate code in an otherwise valid body still map.

**Doubts**

- v1 is deprecated. The live response sent `Deprecation` and `Link: <https://api.frankfurter.dev/v2/rates>; rel="successor-version"`. frankfurter.dev now documents v2. `GET /v2/rates` is a different shape and includes non-ISO quotes such as `AAVE` and `ADA`, which `Currency.getInstance` rejects, so I did not switch. `GET /v2/providers/ecb/rates?base=EUR` on the same day was the ECB book for 2026-12-01 plus a row for EUR itself. Staying on `/v1/latest` matches the plan, the fixture, and your sample. Worth deciding before v1 is removed.
- The exception's cause can still hold the upstream body inside `RestClientException`. M4 must not copy `getCause().getMessage()` into the `ProblemDetail`. I did not log the failure, because that message would land in the log. M5 is the logging milestone.
- The timeout test reads the private `readTimeout` and `httpClient` fields of `JdkClientHttpRequestFactory`. There is no getter. A Spring rename would break the test, not the timeout.
- Two callers can miss the cache together and both call Frankfurter. A slower call that started first can also overwrite a newer book and move that entry's expiry backwards. I left that race. The map is a `ConcurrentHashMap` and the cached value is immutable.
- Exactly 15 minutes is a miss. If you wanted the entry to survive that instant, the comparison would change and the expiry test would move.

**CodeRabbit on the PR**

- Accepted: an empty `"rates": {}` book passed the null check, `ReferenceRates` accepted it, and `latest` cached it for 15 minutes. Every later cross rate then threw `UnknownCurrencyException` until the entry expired. `toRates` now rejects an empty map with `ReferenceRatesUnavailableException` before the cache write. The test returns an empty book and then the fixture, and the second call hits Frankfurter again.
- Left: plain `http` is still allowed, alongside `https`. The default and `application.yaml` are `https`. `http://localhost` is there so a local stub can be configured. The currency argument still cannot choose the host. CodeRabbit marked this trivial, and repeated it on the follow-up. Forcing https would reject that stub.
- Accepted on the follow-up: the unknown-base test used `"rates": {}`, so the new empty-book check failed it before `currency("XYZ")` ran. The body now has a real USD rate and the same unknown base.
- Left on the follow-up: the exception cause can still be the Spring exception, which may contain the upstream body. The message itself does not. No caller logs that chain or copies it into a response yet. M4 must keep it out of `ProblemDetail`. I did not drop the cause.
- Left on the third pass: the HTTP point again, this time marked minor. The same pass also said a missing or expired key is not marked in flight, so concurrent callers each hit Frankfurter, and an earlier slower refresh can replace a later one and move the expiry backwards. I left both. The plan asks for a small in-memory map, and nothing else calls the provider yet.

## Takeaways (for the interview)

- Where the agent saved the most time:
- Where it needed a tighter spec or got things wrong:
- What the gates or reviewers caught that I might have missed:
- What I'd change for a team setting:
