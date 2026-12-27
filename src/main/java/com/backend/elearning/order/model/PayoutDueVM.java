package com.backend.elearning.order.model;

/** What an instructor has to be paid. {@code account} is null when they saved none. */
public record PayoutDueVM(
        Long instructorId, String fullName, String email, long amount, long earningCount, PayoutAccountVM account) {

    /** For the query, in which the bank account is optional. */
    public PayoutDueVM(
            Long instructorId,
            String firstName,
            String lastName,
            String email,
            Long amount,
            Long earningCount,
            String bankName,
            String accountNumber,
            String accountName) {
        this(
                instructorId,
                firstName + " " + lastName,
                email,
                amount,
                earningCount,
                accountNumber == null ? null : new PayoutAccountVM(bankName, accountNumber, accountName));
    }
}
