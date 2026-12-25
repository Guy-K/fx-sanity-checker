package io.github.guyk.fxcheck.rates;

import java.math.BigDecimal;
import java.util.Map;

/** JSON body of {@code GET /v1/latest} and {@code GET /v1/{date}}. {@code amount} is ignored. */
record FrankfurterRatesResponse(String base, String date, Map<String, BigDecimal> rates) {}
