package com.backend.elearning.common.validation;

import com.backend.elearning.common.language.LanguageProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class SupportedLanguageValidator implements ConstraintValidator<SupportedLanguage, String> {

    private final LanguageProperties languages;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null
                || languages.supported().stream()
                        .anyMatch(language -> language.toLanguageTag().equals(value));
    }
}
