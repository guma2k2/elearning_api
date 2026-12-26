package com.backend.elearning.identity.internal.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Base32EncoderTest {

    /** The test vectors of RFC 4648, without the padding that authenticator apps do not expect. */
    @ParameterizedTest
    @CsvSource({"f, MY", "fo, MZXQ", "foo, MZXW6", "foob, MZXW6YQ", "fooba, MZXW6YTB", "foobar, MZXW6YTBOI"})
    void matchesTheRfc(String text, String expected) {
        assertThat(Base32Encoder.encode(text.getBytes(StandardCharsets.UTF_8))).isEqualTo(expected);
    }

    @Test
    void encodesBytesAbove127() {
        assertThat(Base32Encoder.encode(new byte[] {-1, -1, -1, -1, -1})).isEqualTo("77777777");
    }
}
