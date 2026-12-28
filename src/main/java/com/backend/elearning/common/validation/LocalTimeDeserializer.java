package com.backend.elearning.common.validation;

import com.backend.elearning.common.util.LocalTimes;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Refuses a time zone, a fraction of a second and a number, which Jackson would otherwise accept or cut. */
public class LocalTimeDeserializer extends ValueDeserializer<LocalDateTime> {

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.currentToken() != JsonToken.VALUE_STRING) {
            return (LocalDateTime) context.handleUnexpectedToken(LocalDateTime.class, parser);
        }
        String text = parser.getString();
        try {
            return LocalTimes.parse(text);
        } catch (DateTimeException _) {
            return (LocalDateTime)
                    context.handleWeirdStringValue(LocalDateTime.class, text, "expected yyyy-MM-ddTHH:mm:ss");
        }
    }
}
