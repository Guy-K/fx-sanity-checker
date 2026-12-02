package io.github.guyk.fxcheck.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** A two-way quote: pair, bid, ask and the time it was produced. */
public record Quote(CurrencyPair pair, BigDecimal bid, BigDecimal ask, Instant timestamp) {

  public Quote {
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(bid, "bid");
    Objects.requireNonNull(ask, "ask");
    Objects.requireNonNull(timestamp, "timestamp");
  }
}
