package com.backend.elearning.payment.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** The body of SePay's webhook. SePay decides its names, so they are not in snake_case. The date is in Vietnam time. */
@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record SePayTransferVM(
        @NotNull Long id,

        @NotNull @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        LocalDateTime transactionDate,

        @NotBlank String accountNumber,
        String code,
        String content,
        @NotBlank String transferType,
        @NotNull Long transferAmount,
        String referenceCode) {}
