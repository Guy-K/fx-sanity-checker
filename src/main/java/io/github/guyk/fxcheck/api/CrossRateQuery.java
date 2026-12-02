package io.github.guyk.fxcheck.api;

import jakarta.validation.constraints.NotBlank;

/** Query for {@code GET /api/v1/rates/cross}. The rate is quoted through EUR. */
@DistinctCurrencies
public record CrossRateQuery(
    @NotBlank(message = "must not be blank") @KnownCurrency String from,
    @NotBlank(message = "must not be blank") @KnownCurrency String to) {}
