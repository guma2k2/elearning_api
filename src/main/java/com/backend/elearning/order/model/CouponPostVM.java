package com.backend.elearning.order.model;

import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.common.validation.LocalTimeDeserializer;
import com.backend.elearning.common.validation.WholeNumberDeserializer;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;
import tools.jackson.databind.annotation.JsonDeserialize;

/** The times are local times in {@code timezone} or, without it, in the time zone of the account. */
public record CouponPostVM(
        @NotNull(message = "code must not be null")
        @Pattern(
                regexp = "\\s*[A-Za-z0-9_-]{1,50}\\s*",
                message = "code must have 1 to 50 unaccented letters, digits, - or _")
        String code,

        @NotNull(message = "discount_percent must not be null")
        @Min(value = 1, message = "discount_percent must be at least 1")
        @Max(value = 100, message = "discount_percent must be at most 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer discountPercent,

        @Min(value = 1, message = "max_uses must be at least 1") @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxUses,

        @NotNull(message = "start_time must not be null") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime startTime,

        @NotNull(message = "end_time must not be null") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime endTime,

        @KnownTimeZone String timezone) {}
