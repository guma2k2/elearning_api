package com.backend.elearning.common.language;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.Arrays;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;

/**
 * Finds a text in {@code resources/messages} and fills in its {@code %s}. MessageFormat is not used, because it writes
 * id 1234 as 1,234.
 */
@RequiredArgsConstructor
public class Translator {

    private static final String ERROR_PREFIX = "error.";

    private final MessageSource messageSource;

    public String translate(Locale language, String key, Object... args) {
        return fill(language, messageSource.getMessage(key, null, language), args);
    }

    public String translate(Locale language, ErrorCode errorCode, Object... args) {
        String key = ERROR_PREFIX + errorCode.getCode();
        return fill(language, messageSource.getMessage(key, null, errorCode.getMessage(), language), args);
    }

    /** For a text whose English version is in the code. */
    public String translate(Locale language, Phrase phrase) {
        String text = messageSource.getMessage(phrase.key(), null, phrase.english(), language);
        return fill(language, text, phrase.args().toArray());
    }

    private String fill(Locale language, String text, Object... args) {
        if (args.length == 0) {
            return text;
        }
        Object[] translated = Arrays.stream(args)
                .map(arg -> arg instanceof Phrase phrase ? translate(language, phrase) : arg)
                .toArray();
        return text.formatted(translated);
    }
}
