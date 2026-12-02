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
- Two callers can miss the cache together and both call Frankfurter. I left that race. The map is a `ConcurrentHashMap` and the cached value is immutable.
- Exactly 15 minutes is a miss. If you wanted the entry to survive that instant, the comparison would change and the expiry test would move.

**CodeRabbit on the PR**

- Accepted: an empty `"rates": {}` book passed the null check, `ReferenceRates` accepted it, and `latest` cached it for 15 minutes. Every later cross rate then threw `UnknownCurrencyException` until the entry expired. `toRates` now rejects an empty map with `ReferenceRatesUnavailableException` before the cache write. The test returns an empty book and then the fixture, and the second call hits Frankfurter again.
- Left: plain `http` is still allowed, alongside `https`. The default and `application.yaml` are `https`. `http://localhost` is there so a local stub can be configured. The currency argument still cannot choose the host. CodeRabbit marked this trivial, and repeated it on the follow-up. Forcing https would reject that stub.
- Accepted on the follow-up: the unknown-base test used `"rates": {}`, so the new empty-book check failed it before `currency("XYZ")` ran. The body now has a real USD rate and the same unknown base.
- Left on the follow-up: the exception cause can still be the Spring exception, which may contain the upstream body. The message itself does not. No caller logs that chain or copies it into a response yet. M4 must keep it out of `ProblemDetail`. I did not drop the cause.

### M4 draft

**What I did**

- Tests first. `@WebMvcTest` on `RatesController` and `QuotesController` with `@MockitoBean ReferenceRateProvider` and a fixed clock (2026-12-02T10:15:30Z). Happy paths: latest book, lower-case base, cross GBP/JPY through EUR, cross EUR/USD, quote PASS for EURUSD (amounts compared with the real `QuoteChecker`), lower-case `eur/usd`, GBPJPY priced from the EUR book, and a zero bid returning 200 `FAIL` / `NON_POSITIVE_PRICE` rather than 400. Validation: missing and blank query fields, unknown and non-code currencies, the same currency twice, empty and partial quote bodies, malformed pair, unknown pair currency, same-currency pair, and a pair whose text is a class name. Unreadable JSON, a non-numeric bid, a bad timestamp, and a missing body are 400 with no `errors` array. A currency missing from the book is 400 with the domain message. 502 on latest, cross, and check when the provider throws `ReferenceRatesUnavailableException` whose message and cause name the upstream type. A reference rate that rounds to zero is the same 502, and the body does not contain "rounds to zero". An unexpected exception is 500. 404, 405, and 415 are problem details too. Every error body is `application/problem+json` and is checked for `Exception`, stack frames, `io.github.guyk`, `org.springframework`, Jackson, and `Frankfurter`. `Accept: application/json` still gets problem JSON. A `url` query parameter is ignored. `ApiContextSmokeTest` is the `@SpringBootTest` that starts the context with the provider mocked, checks `fxcheck.policy.*` against `QuoteCheckPolicy.defaults()`, and checks that Actuator serves `/actuator/health` and not info, env, or liveness.
- `GET /api/v1/rates/latest?base=`, `GET /api/v1/rates/cross?from=&to=`, `POST /api/v1/quotes/check`. Request records carry the bean validation. `QuoteCheckResult` is the check response. Latest and cross use response records so currency codes are strings. The cross body is `base`, `from`, `to`, `rate`, `date`.
- One `ApiExceptionHandler` extending `ResponseEntityExceptionHandler`. Boot's own problem-detail handler backs off because of that. 400 for validation and for `InvalidCurrencyPairException` / `UnknownCurrencyException`. 502 for `ReferenceRatesUnavailableException` and `InvalidReferenceRateException`. The unavailable exception's message and cause are not read. A domain message that is blank, has a line break, or contains `Exception`, `java.`, or `org.` is replaced with "The request is not valid".
- `fxcheck.policy.*` in `application.yaml` (the file that was already there), bound to `QuoteCheckPolicyProperties`, defaults 20, 100, 5m, 4. JSON numbers are read as `BigDecimal`. Actuator web and JMX exposure is `health` only, details never. Boot 4 turns health probes on by default, which served `/actuator/health/liveness`; probes are off. `spring.mvc.problemdetails.enabled` is true, and `spring.web.error.*` does not include stack traces, exception names, messages, or binding errors.
- README "Try it" has the three curls, the `QQQ` error, and health.
- `./mvnw spotless:apply` then `./mvnw -B verify`: 195 tests, JaCoCo lines 385/390 and branches 129/136, check passed (it still excludes `*Application`), SpotBugs 0 bugs. Domain types did not change, so I did not re-run PIT.

**Decisions**

- Quote checks and the cross endpoint both call `latest(EUR)`. `GET /latest?base=` still accepts any known code. One book means the cross and the checker cannot disagree by a rounding difference between two Frankfurter bases.
- A zero or negative bid is a checker `FAIL`, not a 400. The rules table already owns that case.
- I did not log the 502. M3's cause can still hold the upstream body, and M5 is the logging milestone.
- The `Clock` bean stays in `FrankfurterConfig`. `QuoteCheckConfig` only asks for one. The slice test supplies a fixed clock because it does not load the Frankfurter config.
- Same currency on a cross is a field error on `to`. On a pair it is a field error on `pair`, using the domain message.

**Doubts**

- Forcing every check through EUR is a choice. `latest(pair.base())` would also be a valid reading of the provider, and it would use more cache entries.
- The cross JSON shape is not in the plan. I added `base` so the euro book is visible. Drop it if you want `from`, `to`, `rate`, and `date` only.
- Three handler paths are untested: a 400 that reaches `handleExceptionInternal` instead of the validation override, a blank bean-validation message, and a `WebRequest` that is not a servlet request. A non-standard status code is the other uncovered branch there.
- A negative `fxcheck.policy.max-spread-bps` still binds. M2 left negative limits alone. It would warn on every positive spread.
- The five-second future allowance is still not a policy field.

**CodeRabbit on the PR, and what I changed**

- Accepted: `bid` and `ask` only had `@NotNull`. Jackson 3 (3.1.8) parses a short token such as `1e-1000000000` as a `BigDecimal` of that scale. Its 100_000 scale check runs only when a decimal is converted to a `BigInteger`, and `USE_BIG_DECIMAL_FOR_FLOATS` never does that conversion. `QuoteChecker` then aligns the two prices with `add` and `subtract` before `DECIMAL64`. `@BoundedScale` rejects an absolute scale above 16 on the request record, so the checker never sees it. 16 still allows a normal FX price with trailing zeros (`1.0841000000000000`). Zero and negative prices are still 200 `FAIL` / `NON_POSITIVE_PRICE`, including `0.00` and `-1.5`. `1e16` is accepted and the check runs. `1e-17`, `1e17`, `1e-1000000000` and `1e1000000000` are 400 field errors, and the provider is not called.
- Accepted: `handleExceptionInternal` built a new response and dropped Spring's headers. 405 now keeps `Allow` (the test requires `GET`) and 415 keeps `Accept`. The body is still `application/problem+json`.
- Accepted, trivial: the seven sanitising cases in `ApiExceptionHandlerTest` are one parameterised table, including null. The valid domain message stays its own test.
- Left: two requests can still miss the cache together and both call Frankfurter. M3 recorded that race. Coalescing the refresh is a change to the provider, and each call still has the 2 s connect and 5 s read timeouts. I did not add a lock in this pass.
- After this follow-up: `./mvnw spotless:apply` then `./mvnw -B verify`. 213 tests, JaCoCo lines 391/396 and branches 135/142, SpotBugs 0 bugs. Domain types did not change, so I did not re-run PIT.

**Cursor reviewers before merge, and what I changed**

- Accepted, quality "Should fix": `QuoteCheckPolicyProperties` accepted a negative spread, deviation, quote age, or reference age. A negative spread limit makes every positive spread a warning, so a bad `application.yaml` would ship. The compact constructor now rejects each of those with `IllegalArgumentException` ("must be zero or positive"). Zero still binds: the domain already allows a zero limit, and `max-spread-bps=0` is a real strict policy. `QuoteCheckPolicy` itself is unchanged, which is the M2 decision.
- Accepted, test gaps. `GET /rates/latest` was only shown for EUR. `USD` and `usd` now both return a USD book and call `latest` with `Currency` USD. Quote timestamps were only the clock instant. The check now covers five seconds ahead (PASS), six seconds ahead (`FUTURE_QUOTE` / FAIL), five minutes old (PASS), and six minutes old (`STALE_QUOTE` / WARN). The slice tests used the default 20 bps, so a mis-wired policy would still pass. `ConfiguredPolicyApiTest` sets `max-spread-bps=0`; the same 1.0841/1.0843 quote, which passes at 20, comes back `WARN` / `SPREAD_TOO_WIDE`.
- Left: the two quality nits. This session did not have their text, so I did not guess at them.
- The negative-bound gap and the timestamp/currency holes are the concrete reviewer catches for the interview. The suite was green while a negative spread limit would warn on every quote, and while a future or stale quote had never been sent through the controller.
- After this pass: `./mvnw spotless:apply` then `./mvnw -B verify`. 225 tests, JaCoCo lines 399/404 and branches 139/146, SpotBugs 0 bugs. Domain types did not change, so I did not re-run PIT.
- CodeRabbit on that push repeated the cache-miss race. Left again, for the same reason as the previous pass. It also asked for one nanosecond either side of the five-second and five-minute limits, because a quote six seconds or six minutes away would still fail if the age were truncated to a whole second or minute. Those four timestamps are now in the same table, beside the exact limits. `./mvnw -B verify` stayed green: 229 tests.

### M6 draft

**What I did**

- Curled `https://api.frankfurter.dev/v1/2026-09-03..2026-12-02?base=EUR&symbols=GBP` once, at 17:37 GMT on 2 Dec 2026. The body is `analysis/tests/fixtures/eurgbp-2026-09-03-2026-12-02.json` (1948 bytes, no trailing newline): base EUR, 65 published GBP rates, 0.86055 on 2026-09-03 through 0.83385 on 2026-12-02. Tests read that file. `urllib.request.urlopen` is replaced for the whole module, so the suite does not call Frankfurter.
- Tests first. `pytest analysis` failed collection with `ModuleNotFoundError: No module named 'fx_anomalies'` before the script existed. The script came after. 69 tests.
- `analysis/fx_anomalies.py`, standard library only. `fetch_body` does the HTTP call, `daily_moves` and `select_anomalies` are the maths, `format_report` is the text. `parse_series` turns the JSON into observations, which is how the fixture is scored with no I/O. `python -m fx_anomalies --pair EURGBP --days 90` from `analysis/`, or from the repo root with `PYTHONPATH=analysis`.
- Lookback is calendar days ending on the UTC date. `--days 90` on 2026-12-02 requests `2026-09-03..2026-12-02`. The host is the constant `https://api.frankfurter.dev/v1`. The pair is upper-cased, accepted as `EURGBP` or `EUR/GBP`, and only then fills `base` and `symbols`. The 30 codes are the v1 list from `GET /v1/currencies` the same day. Anything else, including `QQQ` and a real ISO code Frankfurter does not publish (`AED`), is rejected before a request. Same currency is rejected too.
- Timeout is 5 seconds on the urllib call. The body is capped at 1,000,000 bytes. A failure prints one fixed sentence and exits 1. The sentence does not include the upstream body, the reason phrase, or the socket error. argparse errors exit 2.
- The log return is `ln(rate / previous published rate)`. There is no Saturday row, so the Monday 7 Sep return is `ln(0.85894 / 0.85898)`, using Friday. The z-score is the sample mean and sample standard deviation (`statistics.stdev`, n−1) of those returns, and the day itself is inside that sample. A day is printed only when `|z| > threshold`. The default threshold is 3.
- On this window the largest move is 2026-11-19, log return 0.0034877275857740286, z 2.305978935053046. The default run prints `no unusual moves` and exits 0. `--threshold 2` prints 2026-10-02 (z −2.0266126271291123) and 2026-11-19, in that order. A threshold equal to that z prints nothing.
- The threshold edges that are not in the fixture are synthetic. Four returns `0, 0, 0, ln(2)` have sample z 1.5. Population standard deviation would make that `sqrt(3)`, about 1.732, and the test would fail. Exactly 1.5 is not flagged; 1.5 minus 1e−12 is. Eleven returns of which ten are zero and the last is a jump have z `10/sqrt(11)`, about 3.015, and are flagged at 3. Ten returns have z `9/sqrt(10)`, about 2.846, and are not. A flat series has z 0, including at threshold 0. Fewer than three observations is not scored.
- `analysis/pyproject.toml` sets the pytest path and ruff (E, F, I, UP, B, Python 3.12). There is no runtime dependency. `ruff check analysis`, `ruff format --check analysis` and `pytest analysis` passed: 69 tests. Ruff 0.17.6 and pytest 9.2.0 are what `pip install ruff pytest` resolved on this machine. CI installs them the same way. They are not pinned, because the plan's pyproject is the settings and CI does not install from it.
- After the suite, one live run of the same command printed the same lines as the fixture tests for thresholds 3, 2 and 2.3. `EUREUR` exited 1 with `Currencies in a pair must differ`. `EURQQQ` exited 1 with `Unknown currency: QQQ`. Neither of those built a request.

**Decisions**

- Stayed on v1. That is the base URL in the plan and in the Java client. The response carried `Deprecation` and `Link: <https://api.frankfurter.dev/v2/rates>; rel="successor-version"`. v2's series is a list of `{date, base, quote, rate}`, and on this day it is not the same book: v1 has GBP 0.83385 for 2026-12-02 on `/v1/latest`, on `/v1/2026-12-02`, and in the series. v2's row for that day is 0.83471. I did not switch.
- A calm window exits 0. Exit 1 means the pair, the book, or the call failed. I did not make a flagged day into a failing exit.
- `--days` is `end - days`, inclusive of both ends, on the UTC calendar. Not the machine's local zone.
- Days have to be a whole number from 1 to 99999. The 1,000,000 byte cap is what actually bounds a long history. 99999 only rejects a pathological integer before the date arithmetic.
- An `amount` other than 1 is rejected. Scaling every rate by the same amount would leave the log returns unchanged, but it would not be the unit book the rest of the tool uses.
- urllib has one timeout. Five seconds covers connect and read. The Java client splits that into 2 seconds connect and 5 seconds read.
- `.gitignore` now skips `__pycache__/`, `.pytest_cache/` and `.ruff_cache/`. Those are local tool output. The fixture and the script are not ignored.

**Doubts**

- v1 and v2 disagree on a day both claim to have published. The script needs a new parser when v1 goes, and the z-scores will move if the rates do. Same open question as M3.
- The z-score includes the outlier, so one shock is pulled toward the middle and 3 is a high bar. This 90-day EURGBP window flags nothing at the default. A leave-one-out z would be a different number. The 1.5 case is the lock for the definition I used.
- A Monday return covers the weekend. I did not divide by the number of calendar days.
- Exit 0 when a day is flagged is wrong if you want the script to fail a check. It is the right exit if a quiet window is a successful run.
- The currency list will go stale when Frankfurter adds a code. The script will refuse it instead of requesting it. Java still accepts any ISO 4217 code and lets Frankfurter fail later.
- `python -m fx_anomalies` only works when `analysis/` is on the path. The README does not say so yet. That is M7.
- I did not re-run `./mvnw verify`. No Java source changed.
- The pull request opened with no CI run, and an empty commit only started CodeQL. `java` stayed "Expected", which is the required check, so the pull request could not merge. I added `workflow_dispatch` to `.github/workflows/ci.yml` so that workflow can be started by hand on this branch. That is a change the plan did not list. You asked for it after the event was dropped.

**Quality review**

- Accepted the nit: `parse_series` checked for two observations on one date after `json.loads`. Object keys are unique, and a key that parses is one calendar day, so that check could not run. It is gone. `daily_moves` still rejects a duplicate date, because it takes a list. `ruff check`, `ruff format --check` and `pytest analysis` were run again.
- CodeRabbit on the pull request, three comments, all three changed. `b"\xff"` used to raise `UnicodeDecodeError` from `json.loads` and print a traceback; it is now the same "not valid JSON" message and exit 1. A reset or `IncompleteRead` during the body read is "could not be read", and the timeout and HTTP-status messages are unchanged. The default client no longer follows a 301, 302, 303, 307 or 308: the handler raises before a second request and before reading the redirect body, including a redirect that stays on `api.frankfurter.dev`. Tests still do not open a socket. `pytest analysis` is 82 tests. `./mvnw -B spotless:apply verify` passed; no Java source changed.

## Takeaways (for the interview)

- Where the agent saved the most time:
- Where it needed a tighter spec or got things wrong:
- What the gates or reviewers caught that I might have missed:
- What I'd change for a team setting:
