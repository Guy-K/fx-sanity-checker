package io.github.guyk.fxcheck.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Applies the quote rules to one quote and one reference snapshot. */
public final class QuoteChecker {

  private static final Duration FUTURE_QUOTE_TOLERANCE = Duration.ofSeconds(5);
  private static final BigDecimal TWO = new BigDecimal("2");
  private static final BigDecimal TEN_THOUSAND = new BigDecimal("10000");

  private final Clock clock;
  private final QuoteCheckPolicy defaultPolicy;
  private final Map<CurrencyPair, QuoteCheckPolicy> pairPolicies;

  public QuoteChecker(Clock clock, QuoteCheckPolicy policy) {
    this(clock, policy, Map.of());
  }

  /**
   * A pair in {@code pairPolicies} uses that policy instead of the default. EURUSD and USDEUR are
   * separate entries.
   */
  public QuoteChecker(
      Clock clock,
      QuoteCheckPolicy defaultPolicy,
      Map<CurrencyPair, QuoteCheckPolicy> pairPolicies) {
    this.clock = Objects.requireNonNull(clock, "clock");
    this.defaultPolicy = Objects.requireNonNull(defaultPolicy, "defaultPolicy");
    this.pairPolicies = Map.copyOf(Objects.requireNonNull(pairPolicies, "pairPolicies"));
  }

  /** The limits that {@link #check} applies to a quote for {@code pair}. */
  public QuoteCheckPolicy policyFor(CurrencyPair pair) {
    return pairPolicies.getOrDefault(Objects.requireNonNull(pair, "pair"), defaultPolicy);
  }

  /**
   * Checks {@code quote} against {@code reference}. Time comes only from the injected clock, and
   * the clock's zone decides which calendar day is "today". When bid or ask is not positive, spread
   * and deviation are skipped rather than computed.
   */
  public QuoteCheckResult check(Quote quote, ReferenceRates reference) {
    Objects.requireNonNull(quote, "quote");
    Objects.requireNonNull(reference, "reference");

    QuoteCheckPolicy policy = policyFor(quote.pair());
    List<Finding> findings = new ArrayList<>();
    boolean positivePrices = quote.bid().signum() > 0 && quote.ask().signum() > 0;
    BigDecimal mid = null;
    BigDecimal referenceRate = null;
    BigDecimal spreadBps = null;
    BigDecimal deviationBps = null;

    if (!positivePrices) {
      findings.add(
          finding(
              Finding.Code.NON_POSITIVE_PRICE,
              Finding.Severity.FAIL,
              "Bid and ask must both be positive"));
    }
    if (quote.ask().compareTo(quote.bid()) <= 0) {
      findings.add(
          finding(
              Finding.Code.CROSSED_OR_LOCKED, Finding.Severity.FAIL, "Ask must be above the bid"));
    }
    if (positivePrices) {
      mid = quote.bid().add(quote.ask()).divide(TWO, MathContext.DECIMAL64);
      spreadBps =
          quote
              .ask()
              .subtract(quote.bid())
              .divide(mid, MathContext.DECIMAL64)
              .multiply(TEN_THOUSAND);
      if (spreadBps.compareTo(new BigDecimal(policy.maxSpreadBps())) > 0) {
        findings.add(
            finding(
                Finding.Code.SPREAD_TOO_WIDE,
                Finding.Severity.WARN,
                "Spread is wider than the configured limit"));
      }
      referenceRate = reference.unroundedCrossRate(quote.pair().base(), quote.pair().quote());
      deviationBps =
          mid.subtract(referenceRate)
              .abs()
              .divide(referenceRate, MathContext.DECIMAL64)
              .multiply(TEN_THOUSAND);
      if (deviationBps.compareTo(new BigDecimal(policy.maxDeviationBps())) > 0) {
        findings.add(
            finding(
                Finding.Code.DEVIATION_TOO_LARGE,
                Finding.Severity.FAIL,
                "Mid deviates from the reference rate by more than the configured limit"));
      }
    }

    Instant now = clock.instant();
    if (Duration.between(quote.timestamp(), now).compareTo(policy.maxQuoteAge()) > 0) {
      findings.add(
          finding(
              Finding.Code.STALE_QUOTE,
              Finding.Severity.WARN,
              "Quote is older than the configured maximum age"));
    }
    if (Duration.between(now, quote.timestamp()).compareTo(FUTURE_QUOTE_TOLERANCE) > 0) {
      findings.add(
          finding(
              Finding.Code.FUTURE_QUOTE,
              Finding.Severity.FAIL,
              "Quote timestamp is more than 5 seconds ahead of the clock"));
    }

    long referenceAgeDays = ChronoUnit.DAYS.between(reference.date(), LocalDate.now(clock));
    if (referenceAgeDays > policy.maxReferenceAgeDays()) {
      findings.add(
          finding(
              Finding.Code.STALE_REFERENCE,
              Finding.Severity.WARN,
              "Reference rate is older than the configured maximum age"));
    }

    return new QuoteCheckResult(
        worst(findings), findings, mid, referenceRate, spreadBps, deviationBps);
  }

  private static Finding finding(Finding.Code code, Finding.Severity severity, String message) {
    return new Finding(code, severity, message);
  }

  private static Status worst(List<Finding> findings) {
    boolean failed = false;
    boolean warned = false;
    for (Finding finding : findings) {
      switch (finding.severity()) {
        case FAIL -> failed = true;
        case WARN -> warned = true;
      }
    }
    if (failed) {
      return Status.FAIL;
    }
    if (warned) {
      return Status.WARN;
    }
    return Status.PASS;
  }
}
