package com.backend.elearning.payment.model;

public enum ETransactionStatus {
    /** Waiting for the system to find its order. */
    RECEIVED,
    /** Used for an order. */
    APPLIED,
    /** The amount was wrong, so its payment is on the review list. */
    MISMATCHED,
    /** Waiting for an admin. */
    UNMATCHED,
    CLOSED
}
