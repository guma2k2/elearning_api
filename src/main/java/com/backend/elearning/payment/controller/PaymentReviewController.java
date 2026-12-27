package com.backend.elearning.payment.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.payment.model.PaymentReviewVM;
import com.backend.elearning.payment.model.ReviewDecisionVM;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.UUID;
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

/** Payments that the system cannot decide on by itself. */
@RestController
@RequestMapping("/api/v1/admin/payments")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentReviewController {

    PaymentService paymentService;

    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<PageResponse<PaymentReviewVM>>> getWaitingReviews(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getWaitingReviews(pageNum, pageSize)));
    }

    @PutMapping("/{paymentId}/review")
    public ResponseEntity<ApiResponse<Void>> decideReview(
            @PathVariable("paymentId") UUID paymentId, @Valid @RequestBody ReviewDecisionVM request) {
        paymentService.decideReview(paymentId, request.decision());
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
