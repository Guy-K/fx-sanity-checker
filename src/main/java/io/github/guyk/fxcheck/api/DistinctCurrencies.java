package io.github.guyk.fxcheck.api;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Currency;
import java.util.Locale;

/**
 * The two currency codes on a cross-rate query are different. Unknown codes are left to {@link
 * KnownCurrency}.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DistinctCurrencies.Validator.class)
public @interface DistinctCurrencies {

  String message() default "Currencies must differ";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Reports the failure on {@code to}. */
  final class Validator implements ConstraintValidator<DistinctCurrencies, CrossRateQuery> {

    @Override
    public boolean isValid(CrossRateQuery value, ConstraintValidatorContext context) {
      if (value == null
          || value.from() == null
          || value.to() == null
          || value.from().isBlank()
          || value.to().isBlank()) {
        return true;
      }
      try {
        Currency from = Currency.getInstance(value.from().toUpperCase(Locale.ROOT));
        Currency to = Currency.getInstance(value.to().toUpperCase(Locale.ROOT));
        if (from.equals(to)) {
          context.disableDefaultConstraintViolation();
          context
              .buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
              .addPropertyNode("to")
              .addConstraintViolation();
          return false;
        }
        return true;
      } catch (IllegalArgumentException ex) {
        return true;
      }
    }
  }
}
