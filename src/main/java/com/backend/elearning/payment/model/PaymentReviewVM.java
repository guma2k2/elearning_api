package com.backend.elearning.payment.model;

import java.time.Instant;
import java.util.UUID;

public record PaymentReviewVM(
        UUID paymentId,
        UUID orderId,
        String studentEmail,
        EPaymentMethod method,
        long amount,
        /* The total of the bank transfers with a wrong amount. Null without one. */
        Long receivedAmount,
        EReviewReason reason,
        String txnRef,
        String bankTranNo,
        Instant resultAt) {

    public static PaymentReviewVM fromModel(
            Payment payment, String studentEmail, Long receivedAmount, Instant resultAt) {
        return new PaymentReviewVM(
                payment.getId(),
                payment.getOrderId(),
                studentEmail,
                payment.getReviewReason() == EReviewReason.AMOUNT_MISMATCH && receivedAmount != null
                        ? EPaymentMethod.SEPAY
                        : EPaymentMethod.VNPAY,
                payment.getAmount(),
                receivedAmount,
                payment.getReviewReason(),
                payment.getTxnRef(),
                payment.getBankTranNo(),
                resultAt);
    }
}
