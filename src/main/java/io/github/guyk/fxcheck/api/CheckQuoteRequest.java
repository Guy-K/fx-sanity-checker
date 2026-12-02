package io.github.guyk.fxcheck.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Body of {@code POST /api/v1/quotes/check}. Price scale is limited before the checker adds and
 * subtracts the two amounts.
 */
public record CheckQuoteRequest(
    @NotBlank(message = "must not be blank") @CurrencyPairText String pair,
    @NotNull(message = "must not be null") @BoundedScale BigDecimal bid,
    @NotNull(message = "must not be null") @BoundedScale BigDecimal ask,
    @NotNull(message = "must not be null") Instant timestamp) {}
