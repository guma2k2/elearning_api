package com.backend.elearning.order.model;

import com.backend.elearning.common.validation.WholeNumberDeserializer;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** The part of a sale that the instructor gets. Stored in this form, and used as request and response. */
public record RevenueShare(
        @NotNull(message = "instructor_percent must not be null")
        @Min(value = 0, message = "instructor_percent must be at least 0")
        @Max(value = 100, message = "instructor_percent must be at most 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer instructorPercent) {

    public static final RevenueShare DEFAULT = new RevenueShare(50);

    /** Rounded down to whole đồng. */
    public long of(long price) {
        return price * instructorPercent / 100;
    }
}
