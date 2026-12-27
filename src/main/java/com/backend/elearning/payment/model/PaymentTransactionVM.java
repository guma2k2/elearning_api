package com.backend.elearning.payment.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.util.UUID;

public record PaymentTransactionVM(
        Long id,
        EPaymentMethod provider,
        ETransactionReason reason,
        long amount,
        String content,
        String referenceCode,
        UUID orderId,
        String paidAt) {

    public static PaymentTransactionVM fromModel(PaymentTransaction transaction) {
        Payment payment = transaction.getPayment();
        return new PaymentTransactionVM(
                transaction.getId(),
                transaction.getProvider(),
                transaction.getStatus() == ETransactionStatus.RECEIVED
                        ? ETransactionReason.PROCESSING_FAILED
                        : transaction.getReason(),
                transaction.getAmount(),
                transaction.getContent(),
                transaction.getReferenceCode(),
                payment == null ? null : payment.getOrderId(),
                DateTimeUtils.convertLocalDateTimeToString(transaction.getPaidAt()));
    }
}
