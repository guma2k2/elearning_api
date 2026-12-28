package com.backend.elearning.payment.controller;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.Phrase;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.model.SePayQrVM;
import com.backend.elearning.payment.model.SePayRequestVM;
import com.backend.elearning.payment.model.VNPayIpnResponse;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/vn-pay")
    public ResponseEntity<ApiResponse<PaymentVM.VNPayResponse>> pay(
            @Valid @RequestBody PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.createVNPayPayment(request, httpServletRequest)));
    }

    @PostMapping("/sepay")
    public ResponseEntity<ApiResponse<SePayQrVM>> payByBankTransfer(@Valid @RequestBody SePayRequestVM request) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.createSePayPayment(request)));
    }

    @GetMapping("/vn-pay-callback")
    public ResponseEntity<ApiResponse<PaymentVM.VNPayResponse>> payCallbackHandler(
            @RequestParam Map<String, String> vnpParams) {
        PaymentConfirmation confirmation = paymentService.confirmPayment(vnpParams);
        return switch (confirmation) {
            case COMPLETED, ALREADY_COMPLETED ->
                ResponseEntity.ok(ApiResponse.success(new PaymentVM.VNPayResponse("00", "Success", "")));
            case FAILED -> throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
            case UNDER_REVIEW -> throw new ApplicationException(ErrorCode.PAYMENT_UNDER_REVIEW);
            case NOT_FOUND -> throw invalid("phrase.payment.order_not_found", confirmation);
            case AMOUNT_MISMATCH -> throw invalid("phrase.payment.invalid_amount", confirmation);
            case INVALID_SIGNATURE -> throw invalid("phrase.payment.invalid_signature", confirmation);
        };
    }

    private static ApplicationException invalid(String key, PaymentConfirmation confirmation) {
        return new ApplicationException(ErrorCode.PAYMENT_INVALID, Phrase.of(key, confirmation.getIpnMessage()));
    }

    @GetMapping("/vn-pay-ipn")
    public ResponseEntity<VNPayIpnResponse> payIpnHandler(@RequestParam Map<String, String> vnpParams) {
        try {
            return ResponseEntity.ok(VNPayIpnResponse.from(paymentService.confirmPayment(vnpParams)));
        } catch (Exception exception) {
            // VNPay only understands its own format. Caught here, so that a failed commit is included.
            log.error("Could not handle the payment result from VNPay", exception);
            return ResponseEntity.ok(VNPayIpnResponse.UNKNOWN_ERROR);
        }
    }
}
