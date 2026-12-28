package com.backend.elearning.order.model;

import java.time.Instant;
import java.time.YearMonth;

/** A payout as its instructor sees it. */
public record PayoutVM(String month, long amount, String reference, Instant paidAt, String accountNumber) {

    public static PayoutVM fromModel(Payout payout) {
        return new PayoutVM(
                YearMonth.from(payout.getMonth()).toString(),
                payout.getAmount(),
                payout.getReference(),
                payout.getPaidAt(),
                payout.getAccountNumber());
    }
}
