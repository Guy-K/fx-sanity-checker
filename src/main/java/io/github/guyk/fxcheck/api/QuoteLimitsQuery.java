package io.github.guyk.fxcheck.api;

import jakarta.validation.constraints.NotBlank;

/** Query for {@code GET /api/v1/quotes/limits}. */
public record QuoteLimitsQuery(
    @NotBlank(message = "must not be blank") @CurrencyPairText String pair) {}
