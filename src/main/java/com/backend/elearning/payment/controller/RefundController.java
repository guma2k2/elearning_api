package com.backend.elearning.payment.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.payment.model.RefundVM;
import com.backend.elearning.payment.service.PaymentService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/payments")
@RequiredArgsConstructor
public class RefundController {

    private final PaymentService paymentService;

    @GetMapping("/refunds")
    public ResponseEntity<ApiResponse<PageResponse<RefundVM>>> getWaitingRefunds(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getWaitingRefunds(pageNum, pageSize)));
    }

    @PutMapping("/{paymentId}/refunded")
    public ResponseEntity<ApiResponse<Void>> markRefunded(@PathVariable("paymentId") UUID paymentId) {
        paymentService.markRefunded(paymentId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
