package com.backend.elearning.common.exception;

import jakarta.validation.ConstraintViolation;
import java.util.Collection;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;

/** Names the fields and their constraints for the logs, because the messages are in the language of the request. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ValidationErrors {

    public static String describe(Errors errors) {
        return errors.getAllErrors().stream()
                .map(error -> (error instanceof FieldError field ? field.getField() : error.getObjectName()) + ": "
                        + error.getCode())
                .collect(Collectors.joining(", "));
    }

    public static String describe(Collection<ConstraintViolation<?>> violations) {
        return violations.stream()
                .map(violation -> violation.getPropertyPath() + ": "
                        + violation
                                .getConstraintDescriptor()
                                .getAnnotation()
                                .annotationType()
                                .getSimpleName())
                .collect(Collectors.joining(", "));
    }
}
