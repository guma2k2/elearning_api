package com.backend.elearning.common.validation;

import java.time.DateTimeException;
import java.time.Instant;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Accepts only the format of the responses, which ends in Z. Jackson also accepts other offsets and numbers. */
public class UtcInstantDeserializer extends ValueDeserializer<Instant> {

    private static final String UTC_SUFFIX = "Z";

    @Override
    public Instant deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.currentToken() != JsonToken.VALUE_STRING) {
            return (Instant) context.handleUnexpectedToken(Instant.class, parser);
        }
        String text = parser.getString();
        if (!text.endsWith(UTC_SUFFIX)) {
            return refuse(text, context);
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeException _) {
            return refuse(text, context);
        }
    }

    private static Instant refuse(String text, DeserializationContext context) {
        return (Instant) context.handleWeirdStringValue(Instant.class, text, "expected a UTC time that ends in Z");
    }
}
