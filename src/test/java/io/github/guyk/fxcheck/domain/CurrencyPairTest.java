package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Currency;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CurrencyPairTest {

  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");

  @ParameterizedTest
  @CsvSource({
    "EURUSD,EUR,USD",
    "EUR/USD,EUR,USD",
    "eurusd,EUR,USD",
    "eur/usd,EUR,USD",
    "Eur/Usd,EUR,USD",
    "eUrUsD,EUR,USD",
    "GBPJPY,GBP,JPY",
    "gbp/jpy,GBP,JPY"
  })
  void parse_acceptsCompactAndSlashedCodesIgnoringCase(String raw, String base, String quote) {
    CurrencyPair pair = CurrencyPair.parse(raw);

    assertThat(pair.base().getCurrencyCode()).isEqualTo(base);
    assertThat(pair.quote().getCurrencyCode()).isEqualTo(quote);
  }

  @Test
  void parse_treatsCaseAndSeparatorAsTheSamePair() {
    CurrencyPair compact = CurrencyPair.parse("EURUSD");

    assertThat(CurrencyPair.parse("eurusd")).isEqualTo(compact);
    assertThat(CurrencyPair.parse("EUR/USD")).isEqualTo(compact);
    assertThat(CurrencyPair.parse("eur/usd")).isEqualTo(compact);
    assertThat(compact).isNotEqualTo(CurrencyPair.parse("USDEUR"));
    ValueTypeAssertions.assertValueType(
        compact, CurrencyPair.parse("EUR/USD"), CurrencyPair.parse("GBPUSD"));
    assertThat(compact.toString()).contains("EUR").contains("USD");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "\t", "\n"})
  void parse_rejectsBlankInput(String raw) {
    assertThatThrownBy(() -> CurrencyPair.parse(raw))
        .isInstanceOf(InvalidCurrencyPairException.class)
        .hasMessage("Currency pair is required")
        .hasNoCause();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "EUR",
        "EURUS",
        "EURUSDD",
        "EUR-USD",
        "EUR USD",
        "EUR / USD",
        "EURUSD ",
        " EURUSD",
        "/",
        "EUR/",
        "/USD",
        "EUR//USD",
        "EU/RUSD",
        "EUR/US",
        "/EURUS"
      })
  void parse_rejectsAnythingOtherThanSixLettersOrASlash(String raw) {
    assertThatThrownBy(() -> CurrencyPair.parse(raw))
        .isInstanceOf(InvalidCurrencyPairException.class)
        .hasMessage("Currency pair must look like EURUSD or EUR/USD")
        .hasNoCause();
  }

  @ParameterizedTest
  @ValueSource(strings = {"EUREUR", "EUR/EUR", "eureur", "eur/eur", "USD/USD", "gbpgbp"})
  void parse_rejectsSameCurrency(String raw) {
    assertThatThrownBy(() -> CurrencyPair.parse(raw))
        .isInstanceOf(InvalidCurrencyPairException.class)
        .hasMessage("Currencies in a pair must differ")
        .hasNoCause();
  }

  @ParameterizedTest
  @MethodSource("unknownPairs")
  void parse_rejectsUnknownIsoCodes(String raw, String unknownCode) {
    assertThatThrownBy(() -> CurrencyPair.parse(raw))
        .isInstanceOf(InvalidCurrencyPairException.class)
        .isInstanceOf(DomainException.class)
        .hasMessage("Unknown currency: " + unknownCode)
        .hasCauseInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void constructor_rejectsTheSameCurrencyAndNulls() {
    assertThatThrownBy(() -> new CurrencyPair(EUR, EUR))
        .isInstanceOf(InvalidCurrencyPairException.class)
        .hasMessage("Currencies in a pair must differ");
    assertThatThrownBy(() -> new CurrencyPair(null, USD)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new CurrencyPair(EUR, null)).isInstanceOf(NullPointerException.class);
  }

  private static Stream<Arguments> unknownPairs() {
    return Stream.of(
        Arguments.of("ZZZUSD", "ZZZ"),
        Arguments.of("EURZZZ", "ZZZ"),
        Arguments.of("zzz/usd", "ZZZ"),
        Arguments.of("eur/zzz", "ZZZ"),
        Arguments.of("AAA/BBB", "AAA"),
        Arguments.of("123USD", "123"),
        Arguments.of("EUR123", "123"));
  }
}
