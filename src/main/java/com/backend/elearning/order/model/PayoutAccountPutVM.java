package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PayoutAccountPutVM(
        @NotBlank(message = "bank_name must not be blank")
        @Size(max = 100, message = "bank_name must have at most 100 characters")
        String bankName,

        @NotNull(message = "account_number must not be null")
        @Pattern(
                regexp = "[A-Za-z0-9]{6,30}",
                message = "account_number must have 6 to 30 unaccented letters or digits")
        String accountNumber,

        @NotBlank(message = "account_name must not be blank")
        @Size(max = 100, message = "account_name must have at most 100 characters")
        String accountName,

        @NotBlank(message = "current_password must not be blank")
        String currentPassword) {}
