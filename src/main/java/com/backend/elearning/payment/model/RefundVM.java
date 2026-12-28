package com.backend.elearning.payment.model;

import java.time.Instant;
import java.util.UUID;

public record RefundVM(
        UUID paymentId,
        UUID orderId,
        String studentEmail,
        EPaymentMethod method,
        long amount,
        Long refundAmount,
        Instant payDate,
        String bankTranNo) {

    public static RefundVM fromModel(Payment payment, String studentEmail) {
        return new RefundVM(
                payment.getId(),
                payment.getOrderId(),
                studentEmail,
                payment.getMethod(),
                payment.getAmount(),
                payment.getRefundAmount(),
                payment.getPayDate(),
                payment.getBankTranNo());
    }
}
