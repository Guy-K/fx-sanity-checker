package io.github.guyk.fxcheck.api;

import jakarta.validation.constraints.NotBlank;

/** Query for {@code GET /api/v1/rates/daily}. */
public record DailyRatesQuery(
    @NotBlank(message = "must not be blank") @ReferenceDay String date,
    @NotBlank(message = "must not be blank") @KnownCurrency String base) {}
