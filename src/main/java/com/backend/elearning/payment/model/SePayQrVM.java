package com.backend.elearning.payment.model;

/** What a student needs for a bank transfer, with or without the QR code. */
public record SePayQrVM(
        String qrUrl,
        String bank,
        String accountNumber,
        String accountName,
        long amount,
        String content,
        String expiresAt) {}
