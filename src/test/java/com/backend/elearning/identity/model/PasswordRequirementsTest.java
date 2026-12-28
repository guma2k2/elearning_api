package com.backend.elearning.identity.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.common.language.Phrase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PasswordRequirementsTest {

    private static final PasswordRequirements EVERY_TYPE = new PasswordRequirements(8, 64, true, true, true, true);
    private static final PasswordRequirements ONLY_LENGTH = new PasswordRequirements(8, 10, false, false, false, false);

    @Test
    void lengthIsCountedInCharactersWithSpaces() {
        assertThat(ONLY_LENGTH.findUnmet("😀".repeat(7)))
                .map(Phrase::toString)
                .containsExactly("have at least 8 characters");
        assertThat(ONLY_LENGTH.findUnmet("😀".repeat(8))).isEmpty();
        assertThat(ONLY_LENGTH.findUnmet(" 123456 ")).isEmpty();
        assertThat(ONLY_LENGTH.findUnmet("a".repeat(10))).isEmpty();
        assertThat(ONLY_LENGTH.findUnmet("a".repeat(11)))
                .map(Phrase::toString)
                .containsExactly("have at most 10 characters");
    }

    @Test
    void atMost72BytesAreAccepted() {
        PasswordRequirements longest = new PasswordRequirements(8, 72, false, false, false, false);

        assertThat(longest.findUnmet("ế".repeat(24))).isEmpty();
        assertThat(longest.findUnmet("ế".repeat(24) + "a"))
                .map(Phrase::toString)
                .containsExactly("take at most 72 bytes");
        assertThat(longest.findUnmet("a".repeat(72))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "Đường-12, ",
        "đường-12, contain an uppercase letter",
        "ĐƯỜNG-12, contain a lowercase letter",
        "Đường-xy, contain a number",
        "Đường-x٣, contain a number",
        "Đường 12, contain a special character",
        "Đường\u00a012, contain a special character"
    })
    void eachTypeOfCharacterIsRecognized(String password, String unmet) {
        if (unmet == null) {
            assertThat(EVERY_TYPE.findUnmet(password)).isEmpty();
        } else {
            assertThat(EVERY_TYPE.findUnmet(password)).map(Phrase::toString).containsExactly(unmet);
        }
    }

    @Test
    void everythingUnmetIsListed() {
        assertThat(EVERY_TYPE.findUnmet(" "))
                .map(Phrase::toString)
                .containsExactly(
                        "have at least 8 characters",
                        "contain an uppercase letter",
                        "contain a lowercase letter",
                        "contain a number",
                        "contain a special character");
    }
}
