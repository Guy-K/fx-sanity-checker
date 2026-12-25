package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReferenceRatesTest {

  private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");
  private static final Currency GBP = Currency.getInstance("GBP");
  private static final Currency IDR = Currency.getInstance("IDR");
  private static final Currency JPY = Currency.getInstance("JPY");

  @Test
  void crossRate_whenFromIsTheBase_returnsTheStoredRateAtScaleSix() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("1.10")));

    BigDecimal cross = rates.crossRate(EUR, USD);

    assertThat(cross).isEqualTo(new BigDecimal("1.100000"));
    assertThat(cross.scale()).isEqualTo(6);
  }

  @Test
  void crossRate_whenToIsTheBase_returnsTheReciprocal() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("1.085050")));

    assertThat(rates.crossRate(USD, EUR)).isEqualTo(new BigDecimal("0.921617"));
  }

  @Test
  void crossRate_whenNeitherCurrencyIsTheBase_dividesTheTwoRates() {
    ReferenceRates rates =
        rates(Map.of(GBP, new BigDecimal("0.860000"), JPY, new BigDecimal("165.1234567")));

    assertThat(rates.crossRate(GBP, JPY)).isEqualTo(new BigDecimal("192.004019"));
    assertThat(rates.crossRate(JPY, GBP)).isEqualTo(new BigDecimal("0.005208"));
  }

  @Test
  void crossRate_roundsHalfEvenToScaleSix() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("1.2345665")));

    assertThat(rates.crossRate(EUR, USD)).isEqualTo(new BigDecimal("1.234566"));
  }

  @Test
  void crossRate_roundsHalfEvenOnAQuotientAsWellAsAStoredRate() {
    ReferenceRates rates =
        rates(
            Map.of(
                USD, new BigDecimal("1.2345675"),
                GBP, new BigDecimal("1"),
                JPY, new BigDecimal("2.0000005")));

    assertThat(rates.crossRate(EUR, USD)).isEqualTo(new BigDecimal("1.234568"));
    assertThat(rates.crossRate(GBP, JPY)).isEqualTo(new BigDecimal("2.000000"));
    assertThat(rates.crossRate(USD, USD)).isEqualTo(new BigDecimal("1.000000"));
  }

  @Test
  void crossRate_whenTheRateIsAnExactReciprocal_keepsTrailingZeros() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("8")));

    assertThat(rates.crossRate(USD, EUR)).isEqualTo(new BigDecimal("0.125000"));
  }

  @Test
  void crossRate_whenFromAndToAreBothTheBase_isUnknown() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("1.085050")));

    assertThatThrownBy(() -> rates.crossRate(EUR, EUR))
        .isInstanceOf(UnknownCurrencyException.class)
        .hasMessage("No reference rate for EUR");
  }

  @ParameterizedTest
  @CsvSource({"GBP,USD,GBP", "USD,GBP,GBP", "EUR,GBP,GBP", "GBP,EUR,GBP"})
  void crossRate_rejectsACurrencyThatIsNotTheBaseAndNotInTheMap(
      String from, String to, String missing) {
    ReferenceRates rates =
        rates(Map.of(USD, new BigDecimal("1.085050"), JPY, new BigDecimal("165")));

    assertThatThrownBy(() -> rates.crossRate(currency(from), currency(to)))
        .isInstanceOf(UnknownCurrencyException.class)
        .isInstanceOf(DomainException.class)
        .hasMessage("No reference rate for " + missing);
  }

  @Test
  void constructor_copiesTheRateMap() {
    Map<Currency, BigDecimal> input = new HashMap<>();
    input.put(USD, new BigDecimal("1.100000"));
    ReferenceRates rates = rates(input);

    input.put(USD, new BigDecimal("9.900000"));
    input.put(GBP, new BigDecimal("0.500000"));

    assertThat(rates.crossRate(EUR, USD)).isEqualTo(new BigDecimal("1.100000"));
    assertThatThrownBy(() -> rates.crossRate(EUR, GBP))
        .isInstanceOf(UnknownCurrencyException.class);
    assertThat(rates.rates()).containsEntry(USD, new BigDecimal("1.100000"));
    assertThatThrownBy(() -> rates.rates().put(GBP, BigDecimal.ONE))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(rates.base()).isEqualTo(EUR);
    assertThat(rates.date()).isEqualTo(DATE);
  }

  @Test
  void constructor_rejectsAZeroOrNegativeRate() {
    assertThatThrownBy(() -> rates(Map.of(USD, BigDecimal.ZERO)))
        .isInstanceOf(InvalidReferenceRateException.class)
        .isInstanceOf(DomainException.class)
        .hasMessage("Reference rate for USD must be positive");
    assertThatThrownBy(() -> rates(Map.of(USD, new BigDecimal("0.00"))))
        .isInstanceOf(InvalidReferenceRateException.class);
    assertThatThrownBy(() -> rates(Map.of(JPY, new BigDecimal("-1.1"))))
        .isInstanceOf(InvalidReferenceRateException.class)
        .hasMessage("Reference rate for JPY must be positive");
  }

  @Test
  void crossRate_rejectsARateThatRoundsToZero() {
    ReferenceRates tiny = rates(Map.of(USD, new BigDecimal("0.0000004")));
    ReferenceRates half = rates(Map.of(USD, new BigDecimal("0.0000005")));
    ReferenceRates stillPositive = rates(Map.of(USD, new BigDecimal("0.0000006")));
    ReferenceRates huge = rates(Map.of(USD, new BigDecimal("2000000")));

    assertThatThrownBy(() -> tiny.crossRate(EUR, USD))
        .isInstanceOf(InvalidReferenceRateException.class)
        .hasMessage("Reference rate for EUR/USD rounds to zero");
    assertThatThrownBy(() -> half.crossRate(EUR, USD))
        .isInstanceOf(InvalidReferenceRateException.class);
    assertThat(stillPositive.crossRate(EUR, USD)).isEqualTo(new BigDecimal("0.000001"));
    assertThatThrownBy(() -> huge.crossRate(USD, EUR))
        .isInstanceOf(InvalidReferenceRateException.class)
        .hasMessage("Reference rate for USD/EUR rounds to zero");
  }

  @Test
  void unroundedCrossRate_keepsTheDigitsThatScaleSixDrops() {
    ReferenceRates rates =
        rates(Map.of(USD, new BigDecimal("1.0907"), IDR, new BigDecimal("20026.07")));

    assertThat(rates.unroundedCrossRate(IDR, USD)).isEqualByComparingTo("0.00005446400616796006");
    assertThat(rates.crossRate(IDR, USD)).isEqualTo(new BigDecimal("0.000054"));
    assertThat(rates.unroundedCrossRate(IDR, EUR)).isEqualByComparingTo("0.00004993490984501702");
    assertThat(rates.unroundedCrossRate(EUR, USD)).isEqualTo(new BigDecimal("1.0907"));
  }

  @Test
  void unroundedCrossRate_rejectsAMissingCurrencyAndNulls() {
    ReferenceRates rates = rates(Map.of(USD, BigDecimal.ONE));

    assertThatThrownBy(() -> rates.unroundedCrossRate(EUR, GBP))
        .isInstanceOf(UnknownCurrencyException.class)
        .hasMessage("No reference rate for GBP");
    assertThatThrownBy(() -> rates.unroundedCrossRate(null, USD))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("from");
    assertThatThrownBy(() -> rates.unroundedCrossRate(EUR, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("to");
  }

  @Test
  void constructor_rejectsNullsAndNullRates() {
    assertThatThrownBy(() -> new ReferenceRates(null, DATE, Map.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ReferenceRates(EUR, null, Map.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ReferenceRates(EUR, DATE, null))
        .isInstanceOf(NullPointerException.class);

    Map<Currency, BigDecimal> nullValue = new HashMap<>();
    nullValue.put(USD, null);
    assertThatThrownBy(() -> new ReferenceRates(EUR, DATE, nullValue))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void crossRate_rejectsNullCurrencies() {
    ReferenceRates rates = rates(Map.of(USD, BigDecimal.ONE));

    assertThatThrownBy(() -> rates.crossRate(null, USD)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> rates.crossRate(EUR, null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void equalsAndHashCode_followTheComponents() {
    ReferenceRates rates = rates(Map.of(USD, new BigDecimal("1.10")));
    ReferenceRates same = rates(Map.of(USD, new BigDecimal("1.10")));
    ReferenceRates otherDay =
        new ReferenceRates(EUR, DATE.plusDays(1), Map.of(USD, new BigDecimal("1.10")));

    ValueTypeAssertions.assertValueType(rates, same, otherDay);
  }

  private static ReferenceRates rates(Map<Currency, BigDecimal> rates) {
    return new ReferenceRates(EUR, DATE, rates);
  }

  private static Currency currency(String code) {
    return Currency.getInstance(code);
  }
}
