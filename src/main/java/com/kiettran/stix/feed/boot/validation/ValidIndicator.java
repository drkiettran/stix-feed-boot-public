package com.kiettran.stix.feed.boot.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Class-level validation marker for cross-field rules on {@link
 * com.kiettran.stix.feed.boot.domain.Indicator Indicator}.
 *
 * <p>Single-field rules (regex, range, presence) are expressed inline on
 * the record components themselves using stock {@code jakarta.validation}
 * annotations. Cross-field rules — those that compare two fields of the
 * same record — cannot be expressed that way and require a class-level
 * constraint with a companion {@code ConstraintValidator}. The two rules
 * enforced through this annotation are:
 *
 * <ul>
 *   <li>{@code modified} must be greater than or equal to {@code created}</li>
 *   <li>{@code valid_until}, when present, must be strictly after
 *       {@code valid_from}</li>
 * </ul>
 *
 * <p>The split between single-field and cross-field validation mirrors how
 * the framework-free counterpart organizes its imperative rules; the wire
 * shape of the resulting error response is identical between the two
 * variants.
 */
@Target({ ElementType.TYPE, ElementType.TYPE_USE })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = IndicatorConstraintValidator.class)
public @interface ValidIndicator {
    String message() default "Indicator cross-field validation failed";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
