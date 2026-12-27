package com.backend.elearning.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentCodesTest {

    private static final String CODE = "EL7K2M9QX4TB";

    private final PaymentCodes paymentCodes = new PaymentCodes("EL");

    @Test
    void newCodesAreEasyToType() {
        assertThat(Stream.generate(paymentCodes::create).limit(1_000).distinct())
                .hasSize(1_000)
                .allMatch(code -> code.matches("EL[2-9A-HJ-NP-Z]{10}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                CODE,
                "el7k2m9qx4tb",
                "EL7K 2M9Q X4TB",
                "EL7K-2M9Q.X4TB",
                "MBVCB.123.EL7K2M9QX4TB.CT tu 0123",
                "thanh toan khoa hocEL7K2M9QX4TBcam on",
                "el EL7K2M9QX4TB",
                "Chuyển tiền EL7K2M9QX4TB ạ"
            })
    void theCodeIsFoundInTheContent(String content) {
        assertThat(paymentCodes.findIn(null, content)).contains(CODE);
    }

    @Test
    void theSameCodeInBothTextsCountsOnce() {
        assertThat(paymentCodes.findIn(CODE, CODE + " chuyen tien")).containsExactly(CODE);
        assertThat(paymentCodes.findIn(CODE, null)).containsExactly(CODE);
    }

    @Test
    void textWithoutACodeGivesNothing() {
        assertThat(paymentCodes.findIn(null, "chuyen tien")).isEmpty();
        assertThat(paymentCodes.findIn(null, null)).isEmpty();
        // The code may not start in one text and end in the other.
        assertThat(paymentCodes.findIn("EL7K2M", "9QX4TB")).isEmpty();
    }
}
