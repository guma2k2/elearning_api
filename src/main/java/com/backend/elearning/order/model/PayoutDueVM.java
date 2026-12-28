package com.backend.elearning.order.model;

/** What an instructor has to be paid. {@code account} is null when they saved none. */
public record PayoutDueVM(
        Long instructorId, String fullName, String email, long amount, long earningCount, PayoutAccountVM account) {

    public static PayoutDueVM fromProjection(PayoutDueProjection due) {
        return new PayoutDueVM(
                due.getInstructorId(),
                due.getFirstName() + " " + due.getLastName(),
                due.getEmail(),
                due.getAmount(),
                due.getEarningCount(),
                due.getAccountNumber() == null
                        ? null
                        : new PayoutAccountVM(due.getBankName(), due.getAccountNumber(), due.getAccountName()));
    }
}
