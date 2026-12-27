package com.backend.elearning.payment.api;

/** A bank transfer was saved, and its order still has to be found. The code is the one that SePay found, or null. */
public record BankTransferReceivedEvent(Long transactionId, String code) {}
