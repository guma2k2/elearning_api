package com.backend.elearning.common.language;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.Name;
import org.springframework.validation.annotation.Validated;

/** The languages of texts. Each one needs its own file in {@code resources/messages}. */
@Validated
@ConfigurationProperties("app.language")
public record LanguageProperties(
        @NotNull @Name("default") Locale defaultLanguage,
        @NotEmpty List<Locale> supported) {

    @AssertTrue(message = "app.language.default must be one of app.language.supported")
    boolean isDefaultSupported() {
        return supported != null && supported.contains(defaultLanguage);
    }
}
