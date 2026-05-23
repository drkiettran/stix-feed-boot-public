package com.kiettran.stix.feed.boot.validation;

import com.kiettran.stix.feed.boot.domain.Indicator;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Implements the cross-field rules declared by {@link ValidIndicator}.
 *
 * <p>Two design choices are worth noting. First, the default
 * class-level violation is suppressed via {@code
 * disableDefaultConstraintViolation()} and replaced with one violation per
 * failing rule, attached to the relevant property via {@code
 * addPropertyNode(...)}. Without this, a single class-level failure would
 * produce one global error keyed on the type rather than on the offending
 * field — and the resulting JSON {@code details} array would not match the
 * per-field shape the framework-free variant produces.
 *
 * <p>Second, a {@code null} indicator is treated as valid here. The {@code
 * @NotNull} on the controller parameter is the right place to reject null
 * bodies, and emitting a violation here too would produce a duplicate
 * error in the response.
 */
public class IndicatorConstraintValidator implements ConstraintValidator<ValidIndicator, Indicator> {

    @Override
    public boolean isValid(Indicator i, ConstraintValidatorContext ctx) {
        if (i == null) return true;
        boolean valid = true;
        ctx.disableDefaultConstraintViolation();

        if (i.created() != null && i.modified() != null
            && i.modified().isBefore(i.created())) {
            ctx.buildConstraintViolationWithTemplate(
                "must be greater than or equal to created")
               .addPropertyNode("modified")
               .addConstraintViolation();
            valid = false;
        }

        if (i.validFrom() != null && i.validUntil() != null
            && !i.validUntil().isAfter(i.validFrom())) {
            ctx.buildConstraintViolationWithTemplate(
                "must be after valid_from")
               .addPropertyNode("valid_until")
               .addConstraintViolation();
            valid = false;
        }

        return valid;
    }
}
