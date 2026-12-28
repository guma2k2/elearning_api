package com.backend.elearning.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.ZoneId;
import java.util.Set;
import java.util.stream.Collectors;

public class KnownTimeZoneValidator implements ConstraintValidator<KnownTimeZone, String> {

    // PostgreSQL does not know these old names of Java, so a query with one would fail.
    private static final String UNKNOWN_TO_POSTGRESQL = "SystemV/";

    private static final Set<String> NAMES = ZoneId.getAvailableZoneIds().stream()
            .filter(name -> !name.startsWith(UNKNOWN_TO_POSTGRESQL))
            .collect(Collectors.toUnmodifiableSet());

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || NAMES.contains(value);
    }
}
