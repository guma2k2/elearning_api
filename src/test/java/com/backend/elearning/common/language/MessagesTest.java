package com.backend.elearning.common.language;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.common.exception.ErrorCode;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ResourceBundleMessageSource;

/** Fails when a new text has no Vietnamese version, or one with other arguments. */
class MessagesTest {

    private static final Path SOURCES = Path.of("src/main/java");
    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path MESSAGES = Path.of("src/main/resources/messages");
    private static final Pattern PHRASE_KEY = Pattern.compile("\"(phrase\\.[a-z_.]+)\"(?:,\\s*\"([^\"]*)\")?");
    private static final Pattern VALIDATION_KEY = Pattern.compile("\"\\{(validation\\.[a-z_.]+)}\"");
    private static final Pattern OTHER_KEY = Pattern.compile("\"((?:mail|statistic)\\.[a-z_.]+)\"");
    private static final Pattern TEMPLATE_KEY = Pattern.compile("#\\{([a-z_.]+)}");
    private static final Pattern CONSTRAINT_TEXT = Pattern.compile("message\\s*=\\s*\"([^{\"][^\"]*)\"");
    private static final Pattern CONSTRAINT_WITHOUT_TEXT =
            Pattern.compile("@(NotBlank|NotNull|NotEmpty|Size|Min|Max|Email|Pattern|Positive|Digits)\\s");
    // Only the log shows the constraints of settings.
    private static final List<String> SETTINGS_FILES = List.of("Properties.java", "SignInSites.java");
    private static final Pattern ARGUMENT = Pattern.compile("%(?:\\d+\\$)?s|\\$?\\{[^}]+}");

    private final Properties english = load("messages.properties");
    private final Properties vietnamese = load("messages_vi.properties");

    @Test
    void everyErrorCodeHasAVietnameseText() {
        SoftAssertions.assertSoftly(softly -> {
            for (ErrorCode errorCode : ErrorCode.values()) {
                expectTranslation(softly, "error." + errorCode.getCode(), errorCode.getMessage());
            }
        });
    }

    @Test
    void everyPhraseHasAVietnameseText() throws IOException {
        List<MatchResult> phrases = findInSources(PHRASE_KEY);

        assertThat(phrases).isNotEmpty();
        SoftAssertions.assertSoftly(softly -> phrases.forEach(
                phrase -> expectTranslation(softly, phrase.group(1), phrase.group(2) == null ? "" : phrase.group(2))));
    }

    @Test
    void everyOtherTextExistsInBothFiles() {
        SoftAssertions.assertSoftly(softly -> {
            english.stringPropertyNames().forEach(key -> expectTranslation(softly, key, english.getProperty(key)));
            Set<String> onlyVietnamese = new HashSet<>(vietnamese.stringPropertyNames());
            onlyVietnamese.removeIf(key -> key.startsWith("error.") || key.startsWith("phrase."));
            softly.assertThat(english.stringPropertyNames()).containsAll(onlyVietnamese);
        });
    }

    @Test
    void everyConstraintHasAKeyThatExists() throws IOException {
        List<String> used = findInSources(VALIDATION_KEY).stream()
                .map(key -> key.group(1))
                .distinct()
                .toList();
        List<String> withoutText = findInSources(CONSTRAINT_WITHOUT_TEXT).stream()
                .map(constraint -> "jakarta.validation.constraints.%s.message".formatted(constraint.group(1)))
                .distinct()
                .toList();

        assertThat(findInSources(CONSTRAINT_TEXT))
                .extracting(MatchResult::group)
                .isEmpty();
        assertThat(english.stringPropertyNames()).containsAll(used).containsAll(withoutText);
        assertThat(english.stringPropertyNames())
                .filteredOn(key -> key.startsWith("validation."))
                .containsExactlyInAnyOrderElementsOf(used);
    }

    @Test
    void everyOtherKeyInTheCodeAndTheEmailsExists() throws IOException {
        List<String> used = Stream.concat(
                        findInSources(OTHER_KEY).stream(), find(TEMPLATES, ".html", TEMPLATE_KEY).stream())
                .map(key -> key.group(1))
                .distinct()
                .toList();

        assertThat(english.stringPropertyNames())
                .filteredOn(key -> !key.startsWith("validation.") && !key.startsWith("jakarta."))
                .containsExactlyInAnyOrderElementsOf(used);
    }

    @Test
    void noVietnameseErrorIsLeftOver() throws IOException {
        List<String> phrases = findInSources(PHRASE_KEY).stream()
                .map(phrase -> phrase.group(1))
                .toList();
        List<String> errors = Stream.of(ErrorCode.values())
                .map(errorCode -> "error." + errorCode.getCode())
                .toList();

        assertThat(vietnamese.stringPropertyNames())
                .filteredOn(key -> key.startsWith("error.") || key.startsWith("phrase."))
                .allMatch(key -> phrases.contains(key) || errors.contains(key));
    }

    @ParameterizedTest
    @CsvSource({
        "MAIL_SEND_FAILED, Failed to send email, Không gửi được email",
        "MEDIA_UPLOAD_FAILED, Media operation failed, Không xử lý được file",
        "EXPORT_FAILED, Failed to export data, Không xuất được dữ liệu"
    })
    void technicalErrorsHaveAFixedText(ErrorCode errorCode, String inEnglish, String inVietnamese) {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        Translator translator = new Translator(source);

        assertThat(translator.translate(Locale.ENGLISH, errorCode)).isEqualTo(inEnglish);
        assertThat(translator.translate(Locale.of("vi"), errorCode)).isEqualTo(inVietnamese);
    }

    private void expectTranslation(SoftAssertions softly, String key, String englishText) {
        String translation = vietnamese.getProperty(key);
        softly.assertThat(translation).as(key).isNotBlank();
        if (translation != null) {
            softly.assertThat(argumentsOf(translation))
                    .as(key)
                    .containsExactlyInAnyOrderElementsOf(argumentsOf(englishText));
        }
    }

    private static List<String> argumentsOf(String text) {
        return ARGUMENT.matcher(text)
                .results()
                .map(argument -> argument.group().replaceFirst("%\\d+\\$", "%"))
                .toList();
    }

    private static List<MatchResult> findInSources(Pattern pattern) throws IOException {
        return find(SOURCES, ".java", pattern);
    }

    private static List<MatchResult> find(Path folder, String extension, Pattern pattern) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(file -> file.toString().endsWith(extension))
                    .filter(file -> SETTINGS_FILES.stream().noneMatch(file.toString()::endsWith))
                    .flatMap(file -> pattern.matcher(read(file)).results())
                    .toList();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static Properties load(String file) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(MESSAGES.resolve(file))) {
            properties.load(reader);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return properties;
    }
}
