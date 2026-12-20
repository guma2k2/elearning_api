package com.backend.elearning.payment.controller;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentPostVM;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.service.PaymentService;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.ApiResponse;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/vn-pay")
    public ResponseEntity<ApiResponse<PaymentVM.VNPayResponse>> pay(@RequestBody PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.createVNPayPayment(request, httpServletRequest)));
    }

    @GetMapping("/vn-pay-callback")
    public ResponseEntity<ApiResponse<PaymentVM.VNPayResponse>> payCallbackHandler(@RequestParam String vnp_ResponseCode) {
        if (vnp_ResponseCode.equals("00")) {
            return ResponseEntity.ok(ApiResponse.success(new PaymentVM.VNPayResponse("00", "Success", "")));
        } else {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
    }

    @PostMapping("/vn-pay-success")
    public ResponseEntity<ApiResponse<Void>> pay(@RequestBody PaymentPostVM request) {
        paymentService.savePayment(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
