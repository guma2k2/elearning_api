package com.backend.elearning.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;

class TimeDeserializerTest {

    private record Entered(
            @JsonDeserialize(using = LocalTimeDeserializer.class)
            LocalDateTime time) {}

    private record SentBack(
            @JsonDeserialize(using = UtcInstantDeserializer.class)
            Instant time) {}

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void localTimeIsRead() {
        assertThat(mapper.readValue("{\"time\": \"2027-02-01T00:00\"}", Entered.class)
                        .time())
                .isEqualTo(LocalDateTime.of(2027, 2, 1, 0, 0));
        assertThat(mapper.readValue("{\"time\": null}", Entered.class).time()).isNull();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"2027-02-01T00:00:00Z\"",
                "\"2027-02-01T00:00:00+07:00\"",
                "\"2027-02-01 00:00:00\"",
                "\"1799550000\"",
                "\"\"",
                "1799550000",
                "[2027, 2, 1, 0, 0]"
            })
    void otherLocalTimesAreRefused(String value) {
        assertThatThrownBy(() -> mapper.readValue("{\"time\": %s}".formatted(value), Entered.class))
                .isInstanceOf(JacksonException.class);
    }

    @Test
    void utcTimeKeepsItsMicroseconds() {
        assertThat(mapper.readValue("{\"time\": \"2027-02-01T00:00:00.123456Z\"}", SentBack.class)
                        .time())
                .isEqualTo(Instant.parse("2027-02-01T00:00:00.123456Z"));
        assertThat(mapper.readValue("{\"time\": null}", SentBack.class).time()).isNull();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"2027-02-01T07:00:00+07:00\"",
                "\"2027-02-01T00:00:00\"",
                "\"1799550000\"",
                "\"Z\"",
                "\"\"",
                "1799550000"
            })
    void otherUtcTimesAreRefused(String value) {
        assertThatThrownBy(() -> mapper.readValue("{\"time\": %s}".formatted(value), SentBack.class))
                .isInstanceOf(JacksonException.class);
    }
}
