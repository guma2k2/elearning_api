package com.backend.elearning.order.model;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.YearMonth;

public record PayoutPostVM(
        @NotNull(message = "instructor_id must not be null") Long instructorId,

        @NotNull(message = "month must not be null") YearMonth month,

        // Not a Long, because Jackson would cut 100.5 to 100 without an error.
        @NotNull(message = "amount must not be null")
        @Digits(integer = 18, fraction = 0, message = "amount must be a whole number")
        BigDecimal amount,

        @NotBlank(message = "reference must not be blank")
        @Size(max = 100, message = "reference must have at most 100 characters")
        String reference) {}
