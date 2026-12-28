package com.backend.elearning.common.language;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.LocaleResolver;

/** Uses the settings of the real application.yml. */
class LanguageConfigTest {

    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(
                    AutoConfigurations.of(MessageSourceAutoConfiguration.class, ValidationAutoConfiguration.class))
            .withUserConfiguration(LanguageConfig.class);

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    vi                          | vi
                    vi-VN                       | vi
                    VI                          | vi
                    vi-VN,vi;q=0.9,en;q=0.8     | vi
                    fr,vi;q=0.5                 | vi
                    en-GB,vi;q=0.9              | en
                    vi;q=0.1,en;q=0.9           | en
                    vi;q=0,en                   | en
                    fr                          | en
                    *                           | en
                    vi_VN                       | en
                    vi;q=abc                    | en
                    ;;                          | en
                    ''                          | en
                                                | en
                    """)
    void theFirstSupportedLanguageOfTheHeaderIsUsed(String header, String language) {
        app.run(context -> assertThat(languageOf(context.getBean(LocaleResolver.class), header))
                .isEqualTo(Locale.of(language)));
    }

    @Test
    void theDefaultLanguageCanBeChanged() {
        app.withPropertyValues("APP_DEFAULT_LANGUAGE=vi").run(context -> {
            LocaleResolver resolver = context.getBean(LocaleResolver.class);
            for (String header : new String[] {null, "fr", "vi_VN"}) {
                assertThat(languageOf(resolver, header)).isEqualTo(Locale.of("vi"));
            }
            assertThat(languageOf(resolver, "en")).isEqualTo(Locale.ENGLISH);
        });
    }

    @Test
    void aDefaultLanguageThatIsNotSupportedStopsTheApp() {
        app.withPropertyValues("APP_DEFAULT_LANGUAGE=fr")
                .run(
                        context -> assertThat(context)
                                .hasFailed()
                                .getFailure()
                                .rootCause()
                                .isInstanceOfSatisfying(
                                        BindValidationException.class,
                                        failure -> assertThat(failure.getValidationErrors()
                                                        .getAllErrors())
                                                .singleElement()
                                                .satisfies(
                                                        error -> assertThat(error.getDefaultMessage())
                                                                .isEqualTo(
                                                                        "app.language.default must be one of app.language.supported"))));
    }

    @Test
    void phrasesAreTranslatedInsideATextAndEnglishAsAString() {
        Phrase list = Phrase.sentenceOf(List.of(
                Phrase.of("no.such.key", "have %s characters", 1234),
                Phrase.of("no.such.key", "be new"),
                Phrase.of("no.such.key", "be short")));

        assertThat(list).hasToString("have 1234 characters, be new and be short");
        app.run(context -> assertThat(context.getBean(Translator.class).translate(Locale.of("vi"), list))
                .isEqualTo("have 1234 characters, be new và be short"));
    }

    private static Locale languageOf(LocaleResolver resolver, String header) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (header != null) {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, header);
        }
        return resolver.resolveLocale(request);
    }
}
