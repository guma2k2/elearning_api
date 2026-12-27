package com.backend.elearning.payment.model;

/** Why an admin has to check a payment. */
public enum EReviewReason {
    SUSPECTED_FRAUD,
    /** The bank took the money, but the transaction did not succeed at VNPay. */
    REVERSED,
    AMOUNT_MISMATCH,
    NO_ANSWER
}
