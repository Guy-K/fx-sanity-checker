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
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/** An ISO date from the first day of ECB reference rates up to today, in UTC. */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ReferenceDay.Validator.class)
public @interface ReferenceDay {

  String message() default "must be a date such as 2026-12-18";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Blank values are left to {@code @NotBlank}. */
  final class Validator implements ConstraintValidator<ReferenceDay, String> {

    private static final LocalDate FIRST_DAY = LocalDate.of(1999, 1, 4);

    private final Clock clock;

    public Validator(Clock clock) {
      this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      if (value == null || value.isBlank()) {
        return true;
      }
      LocalDate date;
      try {
        date = LocalDate.parse(value);
      } catch (DateTimeParseException ex) {
        return false;
      }
      if (date.isBefore(FIRST_DAY)) {
        return refuse(context, "must not be before " + FIRST_DAY);
      }
      if (date.isAfter(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC))) {
        return refuse(context, "must not be in the future");
      }
      return true;
    }

    private static boolean refuse(ConstraintValidatorContext context, String message) {
      context.disableDefaultConstraintViolation();
      context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
      return false;
    }
  }
}
