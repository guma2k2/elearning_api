package com.backend.elearning.payment.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.util.UUID;

public record PaymentReviewVM(
        UUID paymentId,
        UUID orderId,
        String studentEmail,
        long amount,
        EReviewReason reason,
        String txnRef,
        String bankTranNo,
        String resultAt) {

    public static PaymentReviewVM fromModel(Payment payment) {
        return new PaymentReviewVM(
                payment.getId(),
                payment.getOrderId(),
                payment.getStudentEmail(),
                payment.getAmount(),
                payment.getReviewReason(),
                payment.getTxnRef(),
                payment.getBankTranNo(),
                DateTimeUtils.convertLocalDateTimeToString(payment.getResultAt()));
    }
}
