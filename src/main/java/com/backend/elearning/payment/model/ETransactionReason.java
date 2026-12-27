package com.backend.elearning.payment.model;

/** Why an admin has to handle a transaction. */
public enum ETransactionReason {
    NO_CODE,
    ALREADY_PAID,
    /** Only shown to admins, never stored: the system could not handle the transaction in time. */
    PROCESSING_FAILED
}
