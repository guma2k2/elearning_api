package com.backend.elearning.identity.model;

import com.backend.elearning.common.language.Phrase;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** What a new password must meet right now, also when the policy is turned off. */
public record PasswordRequirements(
        int minLength,
        int maxLength,
        boolean requireUppercase,
        boolean requireLowercase,
        boolean requireNumber,
        boolean requireSpecial) {

    private static final PasswordRequirements MINIMUM_PROTECTION = new PasswordRequirements(
            PasswordPolicy.LOWEST_MIN_LENGTH, PasswordPolicy.HIGHEST_MAX_LENGTH, false, false, false, false);

    public static PasswordRequirements of(PasswordPolicy policy) {
        if (!policy.enabled()) {
            return MINIMUM_PROTECTION;
        }
        return new PasswordRequirements(
                policy.minLength(),
                policy.maxLength(),
                policy.requireUppercase(),
                policy.requireLowercase(),
                policy.requireNumber(),
                policy.requireSpecial());
    }

    /** Every requirement that the password does not meet, worded to follow "Password must". */
    public List<Phrase> findUnmet(String password) {
        List<Phrase> unmet = new ArrayList<>();
        int length = password.codePointCount(0, password.length());
        if (length < minLength) {
            unmet.add(Phrase.of("phrase.password.min_length", "have at least %s characters", minLength));
        }
        if (length > maxLength) {
            unmet.add(Phrase.of("phrase.password.max_length", "have at most %s characters", maxLength));
        }
        // Accented letters take 2 to 3 bytes, so a password can be too long for BCrypt with fewer characters.
        if (password.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.HIGHEST_MAX_LENGTH) {
            unmet.add(
                    Phrase.of("phrase.password.max_bytes", "take at most %s bytes", PasswordPolicy.HIGHEST_MAX_LENGTH));
        }
        if (requireUppercase && containsNo(password, Character::isUpperCase)) {
            unmet.add(Phrase.of("phrase.password.uppercase", "contain an uppercase letter"));
        }
        if (requireLowercase && containsNo(password, Character::isLowerCase)) {
            unmet.add(Phrase.of("phrase.password.lowercase", "contain a lowercase letter"));
        }
        if (requireNumber && containsNo(password, PasswordRequirements::isNumber)) {
            unmet.add(Phrase.of("phrase.password.number", "contain a number"));
        }
        if (requireSpecial && containsNo(password, PasswordRequirements::isSpecial)) {
            unmet.add(Phrase.of("phrase.password.special", "contain a special character"));
        }
        return unmet;
    }

    private static boolean containsNo(String password, IntPredicate type) {
        return password.codePoints().noneMatch(type);
    }

    private static boolean isNumber(int character) {
        return character >= '0' && character <= '9';
    }

    private static boolean isSpecial(int character) {
        return !Character.isLetter(character)
                && !isNumber(character)
                && !Character.isWhitespace(character)
                && !Character.isSpaceChar(character);
    }
}
