package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PayoutAccountPutVM(
        @NotBlank(message = "{validation.bank_name.not_blank}")
        @Size(max = 100, message = "{validation.bank_name.max_length}")
        String bankName,

        @NotNull(message = "{validation.account_number.not_null}")
        @Pattern(regexp = "[A-Za-z0-9]{6,30}", message = "{validation.account_number.format}")
        String accountNumber,

        @NotBlank(message = "{validation.account_name.not_blank}")
        @Size(max = 100, message = "{validation.account_name.max_length}")
        String accountName,

        @NotBlank(message = "{validation.current_password.not_blank}")
        String currentPassword) {}
