package com.backend.elearning.payment.model;

import com.backend.elearning.common.util.DateTimeUtils;

public record RefundVM(
        Long paymentId,
        Long orderId,
        String studentEmail,
        long amount,
        Long refundAmount,
        String payDate,
        String bankTranNo) {

    public static RefundVM fromModel(Payment payment) {
        return new RefundVM(
                payment.getId(),
                payment.getOrderId(),
                payment.getStudentEmail(),
                payment.getAmount(),
                payment.getRefundAmount(),
                DateTimeUtils.convertLocalDateTimeToString(payment.getPayDate()),
                payment.getBankTranNo());
    }
}
