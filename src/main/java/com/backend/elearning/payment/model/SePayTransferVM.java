package com.backend.elearning.payment.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** The body of SePay's webhook. SePay decides its names, so they are not in snake_case. */
@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record SePayTransferVM(
        @NotNull Long id,

        @NotNull @JsonFormat(pattern = DateTimeUtils.PATTERN_NORMAL)
        LocalDateTime transactionDate,

        @NotBlank String accountNumber,
        String code,
        String content,
        @NotBlank String transferType,
        @NotNull Long transferAmount,
        String referenceCode) {}
