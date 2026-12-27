package com.backend.elearning.payment.internal;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Creates the codes that students write in a bank transfer, and finds them again. */
@Component
public class PaymentCodes {

    /** Without 0, O, 1 and I, which are easy to mistype. */
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private static final int RANDOM_LENGTH = 10;

    private final SecureRandom secureRandom = new SecureRandom();
    private final String prefix;
    private final Pattern pattern;

    public PaymentCodes(@Value("${payment.sePay.codePrefix}") String prefix) {
        this.prefix = prefix;
        // Looks ahead, because letters before the code can look like the start of another one.
        this.pattern = Pattern.compile("(?=(%s[0-9A-Z]{%d}))".formatted(Pattern.quote(prefix), RANDOM_LENGTH));
    }

    public String create() {
        return prefix
                + secureRandom
                        .ints(RANDOM_LENGTH, 0, ALPHABET.length())
                        .mapToObj(index -> String.valueOf(ALPHABET.charAt(index)))
                        .collect(Collectors.joining());
    }

    /** Returns everything that looks like a code. Banks may change the case and add spaces or other text. */
    public Set<String> findIn(String... texts) {
        return Arrays.stream(texts)
                .filter(Objects::nonNull)
                .map(text -> text.toUpperCase(Locale.ROOT).replaceAll("[^0-9A-Z]", ""))
                .flatMap(text -> pattern.matcher(text).results())
                .map(match -> match.group(1))
                .collect(Collectors.toSet());
    }
}
