package com.backend.elearning.payment.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.time.LocalDateTime;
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
        String resultAt) {

    public static PaymentReviewVM fromModel(
            Payment payment, String studentEmail, Long receivedAmount, LocalDateTime resultAt) {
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
                DateTimeUtils.convertLocalDateTimeToString(resultAt));
    }
}
