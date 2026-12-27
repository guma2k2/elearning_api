package com.backend.elearning.order.model;

/** Tells the student why an order failed and what to do next. */
public enum EFailureCode {
    PAYMENT_FAILED,
    EXPIRED,
    /** By a new order, or because the course was bought with another one. */
    REPLACED,
    CANCELLED_BY_ADMIN,
    /** The student may have paid already, and should wait instead of paying again. */
    UNDER_REVIEW
}
