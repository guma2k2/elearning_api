package com.backend.elearning.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.identity.model.PasswordPolicy;
import com.backend.elearning.identity.model.PasswordRequirements;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PasswordGeneratorTest {

    private static final int REPETITIONS = 1_000;

    private final PasswordGenerator generator = new PasswordGenerator();

    @ParameterizedTest
    @CsvSource({"8, 64, 16", "20, 64, 20", "8, 10, 10", "8, 8, 8", "16, 16, 16", "72, 72, 72"})
    void everyPasswordMeetsTheRequirements(int minLength, int maxLength, int expectedLength) {
        PasswordRequirements everyType = new PasswordRequirements(minLength, maxLength, true, true, true, true);
        Set<String> generated = new HashSet<>();

        for (int i = 0; i < REPETITIONS; i++) {
            String password = generator.generate(everyType);

            assertThat(password).hasSize(expectedLength);
            assertThat(everyType.findUnmet(password)).isEmpty();
            generated.add(password);
        }

        assertThat(generated).hasSize(REPETITIONS);
    }

    @Test
    void theRequiredTypesAreNotAlwaysAtTheSamePosition() {
        PasswordRequirements special = new PasswordRequirements(8, 64, false, false, false, true);
        Set<Boolean> startsWithSpecial = new HashSet<>();

        for (int i = 0; i < REPETITIONS; i++) {
            startsWithSpecial.add(
                    !Character.isLetterOrDigit(generator.generate(special).charAt(0)));
        }

        assertThat(startsWithSpecial).containsExactlyInAnyOrder(true, false);
    }

    @Test
    void withThePolicyOffTheyHave16LettersAndNumbers() {
        PasswordRequirements turnedOff =
                PasswordRequirements.of(new PasswordPolicy(false, 20, 40, true, true, true, true));

        for (int i = 0; i < REPETITIONS; i++) {
            assertThat(generator.generate(turnedOff)).matches("[A-Za-z2-9]{16}");
        }
    }
}
