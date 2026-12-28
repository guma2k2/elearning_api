package com.backend.elearning.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** One of {@code app.language.supported}, such as {@code vi}. */
@Documented
@Constraint(validatedBy = SupportedLanguageValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface SupportedLanguage {
    String message() default "{validation.language.supported}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
