package com.backend.elearning.order.model;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.YearMonth;

public record PayoutPostVM(
        @NotNull(message = "{validation.instructor_id.not_null}")
        Long instructorId,

        @NotNull(message = "{validation.month.not_null}") YearMonth month,

        // Not a Long, because Jackson would cut 100.5 to 100 without an error.
        @NotNull(message = "{validation.amount.not_null}")
        @Digits(integer = 18, fraction = 0, message = "{validation.amount.whole_number}")
        BigDecimal amount,

        @NotBlank(message = "{validation.reference.not_blank}")
        @Size(max = 100, message = "{validation.reference.max_length}")
        String reference) {}
