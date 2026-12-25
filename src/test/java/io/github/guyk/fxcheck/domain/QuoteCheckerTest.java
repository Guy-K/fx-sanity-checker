package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class QuoteCheckerTest {

  private static final Instant NOW = Instant.parse("2026-06-15T10:15:30Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");
  private static final CurrencyPair EURUSD = CurrencyPair.parse("EURUSD");

  private static final Map<Finding.Code, Finding.Severity> SEVERITY =
      Map.of(
          Finding.Code.NON_POSITIVE_PRICE, Finding.Severity.FAIL,
          Finding.Code.CROSSED_OR_LOCKED, Finding.Severity.FAIL,
          Finding.Code.SPREAD_TOO_WIDE, Finding.Severity.WARN,
          Finding.Code.DEVIATION_TOO_LARGE, Finding.Severity.FAIL,
          Finding.Code.STALE_QUOTE, Finding.Severity.WARN,
          Finding.Code.FUTURE_QUOTE, Finding.Severity.FAIL,
          Finding.Code.STALE_REFERENCE, Finding.Severity.WARN);

  private static final Map<Finding.Code, String> MESSAGE =
      Map.of(
          Finding.Code.NON_POSITIVE_PRICE, "Bid and ask must both be positive",
          Finding.Code.CROSSED_OR_LOCKED, "Ask must be above the bid",
          Finding.Code.SPREAD_TOO_WIDE, "Spread is wider than the configured limit",
          Finding.Code.DEVIATION_TOO_LARGE,
              "Mid deviates from the reference rate by more than the configured limit",
          Finding.Code.STALE_QUOTE, "Quote is older than the configured maximum age",
          Finding.Code.FUTURE_QUOTE, "Quote timestamp is more than 5 seconds ahead of the clock",
          Finding.Code.STALE_REFERENCE, "Reference rate is older than the configured maximum age");

  @ParameterizedTest(name = "{0}")
  @MethodSource("rules")
  void check_appliesEachRuleOnAndJustInsideItsThreshold(
      String name, Quote quote, ReferenceRates reference, Finding.Code code, boolean fires) {
    QuoteCheckResult result = checker().check(quote, reference);

    if (fires) {
      assertThat(result.findings())
          .singleElement()
          .satisfies(finding -> {
            assertThat(finding.code()).isEqualTo(code);
            assertThat(finding.severity()).isEqualTo(SEVERITY.get(code));
            assertThat(finding.message()).isEqualTo(MESSAGE.get(code));
          });
      assertThat(result.status())
          .isEqualTo(codeSeverity(code) == Finding.Severity.FAIL ? Status.FAIL : Status.WARN);
    } else {
      assertThat(result.status()).isEqualTo(Status.PASS);
      assertThat(result.findings()).isEmpty();
      assertThat(result.mid()).isNotNull();
      assertThat(result.referenceRate()).isNotNull();
      assertThat(result.spreadBps()).isNotNull();
      assertThat(result.deviationBps()).isNotNull();
    }
    if (code == Finding.Code.NON_POSITIVE_PRICE && fires) {
      assertThat(result.mid()).isNull();
      assertThat(result.referenceRate()).isNull();
      assertThat(result.spreadBps()).isNull();
      assertThat(result.deviationBps()).isNull();
    }
  }

  @Test
  void check_whenTheQuoteAgreesWithAFreshReference_passesWithNoFindings() {
    QuoteCheckResult result =
        checker().check(quote("1.0841", "1.0843", NOW), reference("1.0842", TODAY.minusDays(1)));

    assertThat(result.status()).isEqualTo(Status.PASS);
    assertThat(result.findings()).isEmpty();
    assertThat(result.mid()).isEqualByComparingTo("1.0842");
    assertThat(result.referenceRate()).isEqualTo(new BigDecimal("1.0842"));
    assertThat(result.spreadBps()).isEqualByComparingTo("1.844678103670909");
    assertThat(result.deviationBps()).isEqualByComparingTo("0");
    assertThatThrownBy(() -> result.findings().add(finding(Finding.Code.STALE_QUOTE)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void check_whenAskIsZeroOrNegative_reportsNonPositiveAndCrossedAndSkipsTheMaths() {
    ReferenceRates empty = new ReferenceRates(EUR, TODAY, Map.of());

    QuoteCheckResult zeroAsk = checker().check(quote("1.50", "0", NOW), empty);
    QuoteCheckResult negativeAsk = checker().check(quote("1.50", "-0.01", NOW), empty);
    QuoteCheckResult zeroBid = checker().check(quote("0.00", "1.50", NOW), empty);

    assertThat(zeroAsk.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.NON_POSITIVE_PRICE, Finding.Code.CROSSED_OR_LOCKED);
    assertThat(negativeAsk.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.NON_POSITIVE_PRICE, Finding.Code.CROSSED_OR_LOCKED);
    assertThat(zeroBid.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.NON_POSITIVE_PRICE);
    assertThat(zeroAsk.mid()).isNull();
    assertThat(zeroAsk.spreadBps()).isNull();
    assertThat(zeroAsk.deviationBps()).isNull();
    assertThat(zeroAsk.status()).isEqualTo(Status.FAIL);
  }

  @Test
  void check_whenBothPricesAreZero_doesNotDivideByZero() {
    QuoteCheckResult result =
        checker().check(quote("0", "0", NOW), new ReferenceRates(EUR, TODAY, Map.of()));

    assertThat(result.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.NON_POSITIVE_PRICE, Finding.Code.CROSSED_OR_LOCKED);
    assertThat(result.referenceRate()).isNull();
    assertThat(result.status()).isEqualTo(Status.FAIL);
  }

  @Test
  void check_whenTheMarketIsCrossed_doesNotTreatTheNegativeSpreadAsTooWide() {
    QuoteCheckResult result = checker().check(quote("1.10", "0.90", NOW), reference("1", TODAY));

    assertThat(result.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.CROSSED_OR_LOCKED);
    assertThat(result.spreadBps()).isLessThan(BigDecimal.ZERO);
    assertThat(result.mid()).isEqualByComparingTo("1.00");
    assertThat(result.deviationBps()).isEqualByComparingTo("0");
    assertThat(result.status()).isEqualTo(Status.FAIL);
  }

  @Test
  void check_whenSeveralRulesFire_returnsEveryFindingAndTheWorstStatus() {
    Quote stale = quote("0.90", "1.10", NOW.minus(Duration.ofHours(1)));
    ReferenceRates oldAndFar = reference("1.20", TODAY.minusDays(10));

    QuoteCheckResult result = checker().check(stale, oldAndFar);

    assertThat(result.status()).isEqualTo(Status.FAIL);
    assertThat(result.findings())
        .extracting(Finding::code)
        .containsExactly(
            Finding.Code.SPREAD_TOO_WIDE,
            Finding.Code.DEVIATION_TOO_LARGE,
            Finding.Code.STALE_QUOTE,
            Finding.Code.STALE_REFERENCE);
    assertThat(result.findings()).extracting(Finding::severity).contains(Finding.Severity.FAIL);
    assertThat(result.spreadBps()).isEqualByComparingTo("2000");
    assertThat(result.deviationBps()).isEqualByComparingTo("1666.666666666667");
    assertThat(result.mid()).isEqualByComparingTo("1.00");
    assertThat(result.referenceRate()).isEqualTo(new BigDecimal("1.20"));
  }

  @Test
  void check_whenOnlyWarningsFire_returnsWarn() {
    QuoteCheckResult result =
        checker()
            .check(
                quote("0.90", "1.10", NOW.minus(Duration.ofHours(1))),
                reference("1", TODAY.minusDays(10)));

    assertThat(result.status()).isEqualTo(Status.WARN);
    assertThat(result.findings())
        .extracting(Finding::code)
        .containsExactly(
            Finding.Code.SPREAD_TOO_WIDE, Finding.Code.STALE_QUOTE, Finding.Code.STALE_REFERENCE);
    assertThat(result.findings())
        .allSatisfy(finding -> {
          assertThat(finding.severity()).isEqualTo(Finding.Severity.WARN);
          assertThat(finding.message()).isNotBlank();
        });
  }

  @Test
  void check_comparesThePairBaseToItsQuoteThroughTheReferenceBase() {
    ReferenceRates usdBase =
        new ReferenceRates(USD, TODAY, Map.of(EUR, new BigDecimal("0.920000")));
    Quote quote = new Quote(EURUSD, new BigDecimal("1.086857"), new BigDecimal("1.087057"), NOW);

    QuoteCheckResult result = checker().check(quote, usdBase);

    assertThat(result.status()).isEqualTo(Status.PASS);
    assertThat(result.referenceRate()).isEqualTo(new BigDecimal("1.086956521739130"));
    assertThat(result.deviationBps()).isBetween(new BigDecimal("0.0043"), new BigDecimal("0.0045"));
  }

  @Test
  void check_whenTheReferenceWouldRoundToZero_stillChecksTheDeviation() {
    ReferenceRates tiny = new ReferenceRates(EUR, TODAY, Map.of(USD, new BigDecimal("0.0000004")));

    QuoteCheckResult far = checker().check(quote("1.0999", "1.1001", NOW), tiny);
    QuoteCheckResult agrees = checker().check(quote("0.0000003999", "0.0000004001", NOW), tiny);

    assertThat(far.status()).isEqualTo(Status.FAIL);
    assertThat(far.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.DEVIATION_TOO_LARGE);
    assertThat(agrees.status()).isEqualTo(Status.PASS);
    assertThat(agrees.deviationBps()).isEqualByComparingTo("0");
  }

  /**
   * IDR/USD is 0.000054464 with these rates and 0.000054 at scale 6, 86 bps lower. Comparing with
   * the rounded rate failed a quote 50 bps high and passed one 150 bps low.
   */
  @ParameterizedTest(name = "mid {0} bps from the reference: {3}")
  @CsvSource({
    "0, 0.00005446, 0.00005447, PASS",
    "50, 0.00005473, 0.00005474, PASS",
    "-150, 0.00005364, 0.00005365, FAIL"
  })
  void check_whenTheReferenceIsTiny_measuresDeviationFromTheUnroundedRate(
      int bps, String bid, String ask, Status expected) {
    ReferenceRates book =
        new ReferenceRates(
            EUR,
            TODAY,
            Map.of(
                USD,
                new BigDecimal("1.0907"),
                Currency.getInstance("IDR"),
                new BigDecimal("20026.07")));
    Quote quote =
        new Quote(CurrencyPair.parse("IDRUSD"), new BigDecimal(bid), new BigDecimal(ask), NOW);

    QuoteCheckResult result = checker().check(quote, book);

    assertThat(result.status()).isEqualTo(expected);
    assertThat(result.referenceRate()).isEqualByComparingTo("0.00005446400616796006");
    assertThat(result.deviationBps())
        .isBetween(new BigDecimal(Math.abs(bps) - 2), new BigDecimal(Math.abs(bps) + 2));
  }

  @Test
  void check_whenThePairIsMissingFromTheReference_throws() {
    ReferenceRates eurOnly = new ReferenceRates(EUR, TODAY, Map.of());

    assertThatThrownBy(() -> checker().check(quote("1.0841", "1.0843", NOW), eurOnly))
        .isInstanceOf(UnknownCurrencyException.class)
        .hasMessage("No reference rate for USD");
  }

  @Test
  void check_readsEveryLimitFromThePolicy() {
    Quote wide = quote("0.90", "1.10", NOW);
    assertThat(checker().check(wide, reference("1", TODAY)).status()).isEqualTo(Status.WARN);
    assertThat(
            check(wide, reference("1", TODAY), policy(5_000, 100, Duration.ofMinutes(5), 4))
                .status())
        .isEqualTo(Status.PASS);

    Quote offMarket = quote("1.0100", "1.0102", NOW);
    assertThat(checker().check(offMarket, reference("1", TODAY)).status()).isEqualTo(Status.FAIL);
    assertThat(
            check(offMarket, reference("1", TODAY), policy(20, 200, Duration.ofMinutes(5), 4))
                .status())
        .isEqualTo(Status.PASS);

    Quote halfHourOld = quote("1.0841", "1.0843", NOW.minus(Duration.ofMinutes(30)));
    assertThat(checker().check(halfHourOld, reference("1.0842", TODAY)).status())
        .isEqualTo(Status.WARN);
    assertThat(
            check(halfHourOld, reference("1.0842", TODAY), policy(20, 100, Duration.ofHours(1), 4))
                .status())
        .isEqualTo(Status.PASS);

    ReferenceRates tenDaysOld = reference("1.0842", TODAY.minusDays(10));
    Quote fresh = quote("1.0841", "1.0843", NOW);
    assertThat(checker().check(fresh, tenDaysOld).status()).isEqualTo(Status.WARN);
    assertThat(check(fresh, tenDaysOld, policy(20, 100, Duration.ofMinutes(5), 30)).status())
        .isEqualTo(Status.PASS);
  }

  @Test
  void check_usesThePairPolicyOnlyForThatPair() {
    QuoteChecker checker =
        new QuoteChecker(
            CLOCK,
            QuoteCheckPolicy.defaults(),
            Map.of(EURUSD, policy(2_000, 100, Duration.ofMinutes(5), 4)));
    Quote eurUsd = quote("0.90", "1.10", NOW);
    Quote usdEur =
        new Quote(
            CurrencyPair.parse("USDEUR"), new BigDecimal("0.90"), new BigDecimal("1.10"), NOW);

    assertThat(checker.check(eurUsd, reference("1", TODAY)).status()).isEqualTo(Status.PASS);
    assertThat(checker.check(usdEur, reference("1", TODAY)).findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.SPREAD_TOO_WIDE);
  }

  @ParameterizedTest(name = "bid {0}, ask {1}: {2}")
  @CsvSource({"0.9976, 1.0024, PASS", "0.9975, 1.0025, PASS", "0.9974999, 1.0025001, WARN"})
  void check_appliesThePairSpreadLimitOnBothSidesOfItsThreshold(
      String bid, String ask, Status expected) {
    QuoteChecker checker =
        new QuoteChecker(
            CLOCK,
            QuoteCheckPolicy.defaults(),
            Map.of(EURUSD, policy(50, 100, Duration.ofMinutes(5), 4)));

    assertThat(checker.check(quote(bid, ask, NOW), reference("1", TODAY)).status())
        .isEqualTo(expected);
  }

  @Test
  void check_whenThePairLimitIsStricterThanTheDefault_usesThePairLimit() {
    QuoteChecker checker =
        new QuoteChecker(
            CLOCK,
            QuoteCheckPolicy.defaults(),
            Map.of(EURUSD, policy(20, 10, Duration.ofMinutes(5), 4)));
    Quote fiftyBpsHigh = quote("1.0049", "1.0051", NOW);

    assertThat(checker().check(fiftyBpsHigh, reference("1", TODAY)).status())
        .isEqualTo(Status.PASS);
    assertThat(checker.check(fiftyBpsHigh, reference("1", TODAY)).findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.DEVIATION_TOO_LARGE);
  }

  @ParameterizedTest(name = "bid {0}, ask {1}: {2}")
  @CsvSource({"1.0009, 1.0011, PASS", "1.0008, 1.0010, PASS", "1.0009001, 1.0011001, FAIL"})
  void check_appliesThePairDeviationLimitOnBothSidesOfItsThreshold(
      String bid, String ask, Status expected) {
    QuoteChecker checker =
        new QuoteChecker(
            CLOCK,
            QuoteCheckPolicy.defaults(),
            Map.of(EURUSD, policy(20, 10, Duration.ofMinutes(5), 4)));

    assertThat(checker.check(quote(bid, ask, NOW), reference("1", TODAY)).status())
        .isEqualTo(expected);
  }

  @Test
  void check_appliesThePairAgeLimitsOnBothSidesOfTheirThresholds() {
    QuoteChecker checker =
        new QuoteChecker(
            CLOCK,
            QuoteCheckPolicy.defaults(),
            Map.of(EURUSD, policy(20, 100, Duration.ofMinutes(1), 2)));
    Instant onAge = NOW.minus(Duration.ofMinutes(1));
    Quote onLimit = quote("1.0841", "1.0843", onAge);
    Quote pastLimit = quote("1.0841", "1.0843", onAge.minusNanos(1));

    assertThat(checker.check(onLimit, reference("1.0842", TODAY.minusDays(2))).findings())
        .isEmpty();
    assertThat(checker.check(pastLimit, reference("1.0842", TODAY.minusDays(2))).findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.STALE_QUOTE);
    assertThat(checker.check(onLimit, reference("1.0842", TODAY.minusDays(3))).findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.STALE_REFERENCE);
  }

  @Test
  void policyFor_returnsThePairPolicyOnlyForThatPair() {
    QuoteCheckPolicy wide = policy(50, 300, Duration.ofMinutes(1), 2);
    QuoteChecker checker =
        new QuoteChecker(CLOCK, QuoteCheckPolicy.defaults(), Map.of(EURUSD, wide));

    assertThat(checker.policyFor(EURUSD)).isEqualTo(wide);
    assertThat(checker.policyFor(CurrencyPair.parse("USDEUR")))
        .isEqualTo(QuoteCheckPolicy.defaults());
    assertThatThrownBy(() -> checker.policyFor(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("pair");
  }

  @Test
  void constructor_copiesThePairPolicies() {
    Map<CurrencyPair, QuoteCheckPolicy> pairs = new HashMap<>();
    QuoteChecker checker = new QuoteChecker(CLOCK, QuoteCheckPolicy.defaults(), pairs);

    pairs.put(EURUSD, policy(5_000, 100, Duration.ofMinutes(5), 4));

    assertThat(checker.check(quote("0.90", "1.10", NOW), reference("1", TODAY)).status())
        .isEqualTo(Status.WARN);
    assertThatThrownBy(() -> new QuoteChecker(CLOCK, QuoteCheckPolicy.defaults(), null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("pairPolicies");
  }

  @Test
  void check_usesTheInjectedClockForQuoteAge() {
    Quote quote = quote("1.0841", "1.0843", NOW);
    Clock later = Clock.fixed(NOW.plus(Duration.ofMinutes(6)), ZoneOffset.UTC);

    assertThat(checker().check(quote, reference("1.0842", TODAY)).status()).isEqualTo(Status.PASS);
    assertThat(
            new QuoteChecker(later, QuoteCheckPolicy.defaults())
                .check(quote, reference("1.0842", TODAY))
                .findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.STALE_QUOTE);
  }

  @Test
  void check_usesTheClockZoneToDecideWhetherTheReferenceIsStale() {
    Instant late = Instant.parse("2026-06-15T23:30:00Z");
    Quote quote = new Quote(EURUSD, new BigDecimal("1.0841"), new BigDecimal("1.0843"), late);
    ReferenceRates rates =
        new ReferenceRates(EUR, LocalDate.of(2026, 6, 15), Map.of(USD, new BigDecimal("1.0842")));
    QuoteCheckPolicy sameDay = policy(20, 100, Duration.ofMinutes(5), 0);

    QuoteCheckResult utc =
        new QuoteChecker(Clock.fixed(late, ZoneOffset.UTC), sameDay).check(quote, rates);
    QuoteCheckResult kiritimati =
        new QuoteChecker(Clock.fixed(late, ZoneId.of("Pacific/Kiritimati")), sameDay)
            .check(quote, rates);

    assertThat(utc.status()).isEqualTo(Status.PASS);
    assertThat(kiritimati.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.STALE_REFERENCE);
  }

  @Test
  void check_countsCalendarDaysAcrossAWeekend() {
    Clock tuesday = Clock.fixed(Instant.parse("2026-06-16T12:00:00Z"), ZoneOffset.UTC);
    Quote quote =
        new Quote(EURUSD, new BigDecimal("1.0841"), new BigDecimal("1.0843"), tuesday.instant());
    QuoteChecker tuesdayChecker = new QuoteChecker(tuesday, QuoteCheckPolicy.defaults());

    QuoteCheckResult fromFriday =
        tuesdayChecker.check(quote, reference("1.0842", LocalDate.of(2026, 6, 12)));
    QuoteCheckResult stillFridayButOneMoreDay =
        new QuoteChecker(
                Clock.fixed(Instant.parse("2026-06-17T12:00:00Z"), ZoneOffset.UTC),
                QuoteCheckPolicy.defaults())
            .check(
                new Quote(
                    EURUSD,
                    new BigDecimal("1.0841"),
                    new BigDecimal("1.0843"),
                    Instant.parse("2026-06-17T12:00:00Z")),
                reference("1.0842", LocalDate.of(2026, 6, 12)));

    assertThat(fromFriday.status()).isEqualTo(Status.PASS);
    assertThat(stillFridayButOneMoreDay.findings())
        .extracting(Finding::code)
        .containsExactly(Finding.Code.STALE_REFERENCE);
  }

  @Test
  void check_rejectsNullInputs() {
    assertThatThrownBy(() -> new QuoteChecker(null, QuoteCheckPolicy.defaults()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new QuoteChecker(CLOCK, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> checker().check(null, reference("1", TODAY)))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> checker().check(quote("1.0841", "1.0843", NOW), null))
        .isInstanceOf(NullPointerException.class);
  }

  private static Stream<Arguments> rules() {
    Instant onAge = NOW.minus(Duration.ofMinutes(5));
    return Stream.of(
        rule(
            "non-positive price just inside, both prices positive",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY,
            Finding.Code.NON_POSITIVE_PRICE,
            false),
        rule(
            "non-positive price on zero bid",
            "0",
            "1.0843",
            NOW,
            "1.0842",
            TODAY,
            Finding.Code.NON_POSITIVE_PRICE,
            true),
        rule(
            "non-positive price on a zero bid with a different scale",
            "0.00",
            "2",
            NOW,
            "1",
            TODAY,
            Finding.Code.NON_POSITIVE_PRICE,
            true),
        rule(
            "non-positive price on a negative bid",
            "-0.01",
            "1",
            NOW,
            "1",
            TODAY,
            Finding.Code.NON_POSITIVE_PRICE,
            true),
        rule(
            "crossed or locked on a locked market",
            "1.0842",
            "1.0842",
            NOW,
            "1.0842",
            TODAY,
            Finding.Code.CROSSED_OR_LOCKED,
            true),
        rule(
            "crossed or locked just outside, ask below bid",
            "1.0843",
            "1.0841",
            NOW,
            "1.0842",
            TODAY,
            Finding.Code.CROSSED_OR_LOCKED,
            true),
        rule(
            "crossed or locked just inside, ask above bid",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY,
            Finding.Code.CROSSED_OR_LOCKED,
            false),
        rule(
            "spread on the 20 bps limit",
            "0.999",
            "1.001",
            NOW,
            "1",
            TODAY,
            Finding.Code.SPREAD_TOO_WIDE,
            false),
        rule(
            "spread just inside the 20 bps limit",
            "0.99905",
            "1.00095",
            NOW,
            "1",
            TODAY,
            Finding.Code.SPREAD_TOO_WIDE,
            false),
        rule(
            "spread just outside the 20 bps limit",
            "0.9989999",
            "1.0010001",
            NOW,
            "1",
            TODAY,
            Finding.Code.SPREAD_TOO_WIDE,
            true),
        rule(
            "deviation on 100 bps above the reference",
            "1.0099",
            "1.0101",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            false),
        rule(
            "deviation just inside 100 bps above the reference",
            "1.0098",
            "1.0100",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            false),
        rule(
            "deviation just outside 100 bps above the reference",
            "1.0100",
            "1.0102",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            true),
        rule(
            "deviation on 100 bps below the reference",
            "0.9899",
            "0.9901",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            false),
        rule(
            "deviation just inside 100 bps below the reference",
            "0.9900",
            "0.9902",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            false),
        rule(
            "deviation just outside 100 bps below the reference",
            "0.9898",
            "0.9900",
            NOW,
            "1",
            TODAY,
            Finding.Code.DEVIATION_TOO_LARGE,
            true),
        rule(
            "stale quote on the 5 minute limit",
            "1.0841",
            "1.0843",
            onAge,
            "1.0842",
            TODAY,
            Finding.Code.STALE_QUOTE,
            false),
        rule(
            "stale quote just inside the 5 minute limit",
            "1.0841",
            "1.0843",
            onAge.plusNanos(1),
            "1.0842",
            TODAY,
            Finding.Code.STALE_QUOTE,
            false),
        rule(
            "stale quote just outside the 5 minute limit",
            "1.0841",
            "1.0843",
            onAge.minusNanos(1),
            "1.0842",
            TODAY,
            Finding.Code.STALE_QUOTE,
            true),
        rule(
            "future quote on the 5 second limit",
            "1.0841",
            "1.0843",
            NOW.plusSeconds(5),
            "1.0842",
            TODAY,
            Finding.Code.FUTURE_QUOTE,
            false),
        rule(
            "future quote just inside the 5 second limit",
            "1.0841",
            "1.0843",
            NOW.plusSeconds(5).minusNanos(1),
            "1.0842",
            TODAY,
            Finding.Code.FUTURE_QUOTE,
            false),
        rule(
            "future quote just outside the 5 second limit",
            "1.0841",
            "1.0843",
            NOW.plusSeconds(5).plusNanos(1),
            "1.0842",
            TODAY,
            Finding.Code.FUTURE_QUOTE,
            true),
        rule(
            "stale reference on the 4 day limit",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY.minusDays(4),
            Finding.Code.STALE_REFERENCE,
            false),
        rule(
            "stale reference just inside the 4 day limit",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY.minusDays(3),
            Finding.Code.STALE_REFERENCE,
            false),
        rule(
            "stale reference just outside the 4 day limit",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY.minusDays(5),
            Finding.Code.STALE_REFERENCE,
            true),
        rule(
            "stale reference when the reference date is still in the future",
            "1.0841",
            "1.0843",
            NOW,
            "1.0842",
            TODAY.plusDays(1),
            Finding.Code.STALE_REFERENCE,
            false));
  }

  private static Arguments rule(
      String name,
      String bid,
      String ask,
      Instant timestamp,
      String usdPerEur,
      LocalDate date,
      Finding.Code code,
      boolean fires) {
    return Arguments.of(name, quote(bid, ask, timestamp), reference(usdPerEur, date), code, fires);
  }

  private static Quote quote(String bid, String ask, Instant timestamp) {
    return new Quote(EURUSD, new BigDecimal(bid), new BigDecimal(ask), timestamp);
  }

  private static ReferenceRates reference(String usdPerEur, LocalDate date) {
    return new ReferenceRates(EUR, date, Map.of(USD, new BigDecimal(usdPerEur)));
  }

  private static QuoteCheckPolicy policy(
      int maxSpreadBps, int maxDeviationBps, Duration maxQuoteAge, int maxReferenceAgeDays) {
    return new QuoteCheckPolicy(maxSpreadBps, maxDeviationBps, maxQuoteAge, maxReferenceAgeDays);
  }

  private static QuoteChecker checker() {
    return new QuoteChecker(CLOCK, QuoteCheckPolicy.defaults());
  }

  private static QuoteCheckResult check(
      Quote quote, ReferenceRates reference, QuoteCheckPolicy policy) {
    return new QuoteChecker(CLOCK, policy).check(quote, reference);
  }

  private static Finding.Severity codeSeverity(Finding.Code code) {
    return SEVERITY.get(code);
  }

  private static Finding finding(Finding.Code code) {
    return new Finding(code, SEVERITY.get(code), MESSAGE.get(code));
  }
}
