package com.backend.elearning.payment.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Outcome of a VNPay notification, with the acknowledgement VNPay's IPN contract expects for it. */
@Getter
@RequiredArgsConstructor
public enum PaymentConfirmation {
    COMPLETED("00", "Confirm Success"),
    FAILED("00", "Confirm Success"),
    UNDER_REVIEW("00", "Confirm Success"),
    ALREADY_COMPLETED("02", "Order already confirmed"),
    NOT_FOUND("01", "Order not found"),
    AMOUNT_MISMATCH("04", "Invalid amount"),
    INVALID_SIGNATURE("97", "Invalid signature");

    private final String ipnCode;
    private final String ipnMessage;
}
