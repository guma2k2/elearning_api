package com.backend.elearning.common.config;

import com.backend.elearning.common.util.LocalTimes;
import java.time.LocalDateTime;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Reads a local time from a URL parameter in the same format as from a body. */
@Component
public class LocalTimeConverter implements Converter<String, LocalDateTime> {

    @Override
    public LocalDateTime convert(String source) {
        return LocalTimes.parse(source);
    }
}
