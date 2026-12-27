package com.backend.elearning.payment.model;

public enum EReviewDecision {
    /** The money was received. */
    ACCEPT,
    /** The money was not received, or was already paid back. */
    CLOSE
}
