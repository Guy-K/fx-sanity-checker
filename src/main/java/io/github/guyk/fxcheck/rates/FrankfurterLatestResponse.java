package io.github.guyk.fxcheck.rates;

import java.math.BigDecimal;
import java.util.Map;

/** JSON body of {@code GET /v1/latest}. {@code amount} is ignored. */
record FrankfurterLatestResponse(String base, String date, Map<String, BigDecimal> rates) {}
