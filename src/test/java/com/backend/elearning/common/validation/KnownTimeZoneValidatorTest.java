package com.backend.elearning.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class KnownTimeZoneValidatorTest {

    private final KnownTimeZoneValidator validator = new KnownTimeZoneValidator();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Asia/Ho_Chi_Minh", "Asia/Saigon", "America/New_York", "UTC"})
    void namesAreAccepted(String name) {
        assertThat(validator.isValid(name, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+07:00", "GMT+7", "SystemV/PST8", "abc", "", " ", "asia/ho_chi_minh"})
    void otherValuesAreRefused(String name) {
        assertThat(validator.isValid(name, null)).isFalse();
    }
}
