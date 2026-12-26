package com.triageai.incident;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Resolving needs a resolution, and no other status change accepts one. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ResolutionFitsStatus.Validator.class)
@interface ResolutionFitsStatus {

  String message() default "is required to resolve an incident";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  /** Reports the problem on the field {@code resolution}, where the client can show it. */
  class Validator implements ConstraintValidator<ResolutionFitsStatus, ChangeStatusRequest> {

    @Override
    public boolean isValid(ChangeStatusRequest request, ConstraintValidatorContext context) {
      if (request.status() == null) {
        return true; // Reported by its own constraint.
      }
      String resolution = request.resolution();
      if (request.status() == IncidentStatus.RESOLVED) {
        return resolution != null && !resolution.isBlank()
            || report(context, context.getDefaultConstraintMessageTemplate());
      }
      return resolution == null
          || report(context, "is only accepted when the incident is resolved");
    }

    private static boolean report(ConstraintValidatorContext context, String message) {
      context.disableDefaultConstraintViolation();
      context
          .buildConstraintViolationWithTemplate(message)
          .addPropertyNode("resolution")
          .addConstraintViolation();
      return false;
    }
  }
}
