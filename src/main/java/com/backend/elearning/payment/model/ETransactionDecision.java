package com.backend.elearning.payment.model;

public enum ETransactionDecision {
    /** Use the money for the given order. */
    ASSIGN,
    /** The money was paid back, or has nothing to do with courses. */
    CLOSE
}
