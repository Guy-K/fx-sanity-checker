package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class QuoteTest {

  private static final CurrencyPair EURUSD = CurrencyPair.parse("EURUSD");
  private static final Instant TIMESTAMP = Instant.parse("2026-06-15T10:15:30Z");

  @Test
  void holdsThePairBidAskAndTimestamp() {
    Quote quote = new Quote(EURUSD, new BigDecimal("1.0841"), new BigDecimal("1.0843"), TIMESTAMP);

    assertThat(quote.pair()).isEqualTo(EURUSD);
    assertThat(quote.bid()).isEqualByComparingTo("1.0841");
    assertThat(quote.ask()).isEqualByComparingTo("1.0843");
    assertThat(quote.timestamp()).isEqualTo(TIMESTAMP);
    ValueTypeAssertions.assertValueType(
        quote,
        new Quote(EURUSD, new BigDecimal("1.0841"), new BigDecimal("1.0843"), TIMESTAMP),
        new Quote(EURUSD, new BigDecimal("1.0840"), new BigDecimal("1.0843"), TIMESTAMP));
  }

  @Test
  void rejectsNullComponents() {
    BigDecimal bid = new BigDecimal("1.0841");
    BigDecimal ask = new BigDecimal("1.0843");

    assertThatThrownBy(() -> new Quote(null, bid, ask, TIMESTAMP))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Quote(EURUSD, null, ask, TIMESTAMP))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Quote(EURUSD, bid, null, TIMESTAMP))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Quote(EURUSD, bid, ask, null))
        .isInstanceOf(NullPointerException.class);
  }
}
