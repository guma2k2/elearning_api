package com.backend.elearning.common.language;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

/**
 * The first supported language of Accept-Language, in the order of preference. The parent class would prefer an exact
 * match to an earlier one with a country, such as {@code vi} to {@code en-GB}.
 */
class RequestLanguageResolver extends AcceptHeaderLocaleResolver {

    private final LanguageProperties languages;

    RequestLanguageResolver(LanguageProperties languages) {
        this.languages = languages;
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        if (header == null || header.isBlank()) {
            return languages.defaultLanguage();
        }
        Locale supported = Locale.lookup(parse(header), languages.supported());
        return supported == null ? languages.defaultLanguage() : supported;
    }

    private static List<Locale.LanguageRange> parse(String header) {
        try {
            return Locale.LanguageRange.parse(header);
        } catch (IllegalArgumentException _) {
            // Clients send anything here, so a malformed header counts as a missing one.
            return List.of();
        }
    }
}
