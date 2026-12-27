package com.backend.elearning.payment.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.payment.model.PaymentTransactionVM;
import com.backend.elearning.payment.model.TransactionDecisionVM;
import com.backend.elearning.payment.service.PaymentTransactionService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Money that the system cannot use for an order by itself. */
@RestController
@RequestMapping("/api/v1/admin/payments/transactions")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentTransactionController {

    PaymentTransactionService transactionService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<PaymentTransactionVM>>> getWaitingTransactions(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(transactionService.getWaitingTransactions(pageNum, pageSize)));
    }

    @PutMapping("/{transactionId}")
    public ResponseEntity<ApiResponse<Void>> decide(
            @PathVariable("transactionId") Long transactionId, @Valid @RequestBody TransactionDecisionVM request) {
        transactionService.decide(transactionId, request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
