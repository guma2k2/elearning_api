package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.PasswordRequirements;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Creates passwords that are sent by email, so they are easy to read. */
@Component
public class PasswordGenerator {

    static final int USUAL_LENGTH = 16;

    // Without characters that look alike, such as 0 and O.
    private static final String UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWERCASE = "abcdefghijkmnpqrstuvwxyz";
    private static final String NUMBERS = "23456789";
    private static final String SPECIAL = "!@#$%*?";

    private final SecureRandom secureRandom = new SecureRandom();

    public String generate(PasswordRequirements requirements) {
        int length = Math.clamp(USUAL_LENGTH, requirements.minLength(), requirements.maxLength());
        List<Character> password = new ArrayList<>(length);
        String allowed = UPPERCASE + LOWERCASE + NUMBERS;
        if (requirements.requireUppercase()) {
            password.add(pick(UPPERCASE));
        }
        if (requirements.requireLowercase()) {
            password.add(pick(LOWERCASE));
        }
        if (requirements.requireNumber()) {
            password.add(pick(NUMBERS));
        }
        if (requirements.requireSpecial()) {
            password.add(pick(SPECIAL));
            allowed += SPECIAL;
        }
        while (password.size() < length) {
            password.add(pick(allowed));
        }
        // Otherwise the required types would always come first.
        Collections.shuffle(password, secureRandom);
        return password.stream().map(String::valueOf).collect(Collectors.joining());
    }

    private char pick(String characters) {
        return characters.charAt(secureRandom.nextInt(characters.length()));
    }
}
