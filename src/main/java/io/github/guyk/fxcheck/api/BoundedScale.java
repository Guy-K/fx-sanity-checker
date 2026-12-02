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
import java.math.BigDecimal;

/**
 * Rejects a {@link BigDecimal} whose scale would make exact addition or subtraction allocate a huge
 * integer. Null is left to {@code @NotNull}. Zero and negative prices still reach the domain, which
 * reports {@code NON_POSITIVE_PRICE}.
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = BoundedScale.Validator.class)
public @interface BoundedScale {

  /** Largest absolute scale of an ordinary quote price, including trailing zeros. */
  int MAX_SCALE = 16;

  String message() default "scale must be between -16 and 16";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Compares {@link BigDecimal#scale()} with {@link #MAX_SCALE}. */
  final class Validator implements ConstraintValidator<BoundedScale, BigDecimal> {

    @Override
    public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
      if (value == null) {
        return true;
      }
      int scale = value.scale();
      return scale <= MAX_SCALE && scale >= -MAX_SCALE;
    }
  }
}
