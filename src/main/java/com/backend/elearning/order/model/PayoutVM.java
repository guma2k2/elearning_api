package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.time.YearMonth;

/** A payout as its instructor sees it. */
public record PayoutVM(String month, long amount, String reference, String paidAt, String accountNumber) {

    public static PayoutVM fromModel(Payout payout) {
        return new PayoutVM(
                YearMonth.from(payout.getMonth()).toString(),
                payout.getAmount(),
                payout.getReference(),
                DateTimeUtils.convertLocalDateTimeToString(payout.getPaidAt()),
                payout.getAccountNumber());
    }
}
