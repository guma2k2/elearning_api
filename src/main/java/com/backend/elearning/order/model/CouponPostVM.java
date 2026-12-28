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
        @NotNull(message = "{validation.code.not_null}")
        @Pattern(regexp = "\\s*[A-Za-z0-9_-]{1,50}\\s*", message = "{validation.code.coupon_format}")
        String code,

        @NotNull(message = "{validation.discount_percent.not_null}")
        @Min(value = 1, message = "{validation.discount_percent.min}")
        @Max(value = 100, message = "{validation.discount_percent.max}")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer discountPercent,

        @Min(value = 1, message = "{validation.max_uses.min}") @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxUses,

        @NotNull(message = "{validation.start_time.not_null}") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime startTime,

        @NotNull(message = "{validation.end_time.not_null}") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime endTime,

        @KnownTimeZone String timezone) {}
