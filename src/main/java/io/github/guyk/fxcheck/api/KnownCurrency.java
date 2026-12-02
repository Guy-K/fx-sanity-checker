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

/** A currency code {@link Currency#getInstance(String)} accepts, compared case-insensitively. */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = KnownCurrency.Validator.class)
public @interface KnownCurrency {

  String message() default "must be an ISO 4217 currency code";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Blank values are left to {@code @NotBlank}. */
  final class Validator implements ConstraintValidator<KnownCurrency, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      if (value == null || value.isBlank()) {
        return true;
      }
      try {
        Currency.getInstance(value.toUpperCase(Locale.ROOT));
        return true;
      } catch (IllegalArgumentException ex) {
        return false;
      }
    }
  }
}
