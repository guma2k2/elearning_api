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
        @NotBlank(message = "name must not be blank")
        @Size(max = 255, message = "name must have at most 255 characters")
        String name,

        @NotNull(message = "discount_percent must not be null")
        @Min(value = 1, message = "discount_percent must be at least 1")
        @Max(value = 100, message = "discount_percent must be at most 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer discountPercent,

        @NotNull(message = "start_time must not be null") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime startTime,

        @NotNull(message = "end_time must not be null") @JsonDeserialize(using = LocalTimeDeserializer.class)
        LocalDateTime endTime,

        @KnownTimeZone String timezone) {}
