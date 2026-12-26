package com.backend.elearning.identity.internal.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TotpCodesTest {

    private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final Instant NOW = Instant.ofEpochSecond(1_234_567_890);
    private static final long STEP = 41_152_263;

    /** The SHA-1 test vectors of RFC 6238, appendix B. The RFC shows 8 digits, and the last 6 are the short code. */
    @ParameterizedTest
    @CsvSource({
        "59, 94287082",
        "1111111109, 07081804",
        "1111111111, 14050471",
        "1234567890, 89005924",
        "2000000000, 69279037",
        "20000000000, 65353130"
    })
    void matchesTheRfc(long epochSecond, String eightDigits) {
        long step = TotpCodes.stepAt(Instant.ofEpochSecond(epochSecond));

        assertThat(TotpCodes.codeAt(SECRET, step)).isEqualTo(eightDigits.substring(2));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void acceptsTheCurrentCodeAndItsNeighbours(long offset) {
        String code = TotpCodes.codeAt(SECRET, STEP + offset);

        assertThat(TotpCodes.findStep(SECRET, code, NOW, null)).hasValue(STEP + offset);
    }

    @ParameterizedTest
    @ValueSource(longs = {-2, 2})
    void refusesCodesTwoStepsAway(long offset) {
        String code = TotpCodes.codeAt(SECRET, STEP + offset);

        assertThat(TotpCodes.findStep(SECRET, code, NOW, null)).isEmpty();
    }

    @Test
    void refusesTheLastUsedCodeAndOlderOnes() {
        assertThat(TotpCodes.findStep(SECRET, TotpCodes.codeAt(SECRET, STEP), NOW, STEP))
                .isEmpty();
        assertThat(TotpCodes.findStep(SECRET, TotpCodes.codeAt(SECRET, STEP - 1), NOW, STEP))
                .isEmpty();
        assertThat(TotpCodes.findStep(SECRET, TotpCodes.codeAt(SECRET, STEP + 1), NOW, STEP))
                .hasValue(STEP + 1);
    }

    @Test
    void refusesTheCodeOfAnotherSecret() {
        byte[] other = "09876543210987654321".getBytes(StandardCharsets.US_ASCII);

        assertThat(TotpCodes.findStep(SECRET, TotpCodes.codeAt(other, STEP), NOW, null))
                .isEmpty();
    }
}
