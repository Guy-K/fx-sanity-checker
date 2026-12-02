package io.github.guyk.fxcheck.api;

import jakarta.validation.constraints.NotBlank;

/** Query for {@code GET /api/v1/rates/latest}. */
public record LatestRatesQuery(
    @NotBlank(message = "must not be blank") @KnownCurrency String base) {}
