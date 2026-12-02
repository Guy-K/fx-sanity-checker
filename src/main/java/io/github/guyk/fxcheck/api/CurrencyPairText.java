package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.InvalidCurrencyPairException;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A pair {@link CurrencyPair#parse(String)} accepts. Blank values are left to {@code @NotBlank}.
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CurrencyPairText.Validator.class)
public @interface CurrencyPairText {

  String message() default "must look like EURUSD or EUR/USD";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Uses the domain parser so the field error and {@link CurrencyPair#parse} agree. */
  final class Validator implements ConstraintValidator<CurrencyPairText, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      if (value == null || value.isBlank()) {
        return true;
      }
      try {
        CurrencyPair.parse(value);
        return true;
      } catch (InvalidCurrencyPairException ex) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(ex.getMessage()).addConstraintViolation();
        return false;
      }
    }
  }
}
