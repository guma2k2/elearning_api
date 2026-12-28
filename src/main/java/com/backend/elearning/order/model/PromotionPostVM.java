package com.backend.elearning.order.model;

import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.common.validation.LocalTimeDeserializer;
import com.backend.elearning.common.validation.WholeNumberDeserializer;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import tools.jackson.databind.annotation.JsonDeserialize;

/** The times are local times in {@code timezone} or, without it, in the time zone of the account. */
public record PromotionPostVM(
        @NotBlank(message = "{validation.name.not_blank}") @Size(max = 255, message = "{validation.name.max_length}")
        String name,

        @NotNull(message = "{validation.discount_percent.not_null}")
        @Min(value = 1, message = "{validation.discount_percent.min}")
        @Max(value = 100, message = "{validation.discount_percent.max}")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer discountPercent,

        @NotNull(message = "{validation.start_time.not_null}") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime startTime,

        @NotNull(message = "{validation.end_time.not_null}") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime endTime,

        @KnownTimeZone String timezone) {}
