package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.identity.model.User;
import java.time.YearMonth;

/** {@code paidBy} is the id of the admin who marked it. */
public record AdminPayoutVM(
        Long id,
        Long instructorId,
        String fullName,
        String email,
        String month,
        long amount,
        String reference,
        String paidAt,
        Long paidBy,
        PayoutAccountVM account) {

    public static AdminPayoutVM fromModel(Payout payout) {
        User instructor = payout.getInstructor();
        return new AdminPayoutVM(
                payout.getId(),
                instructor.getId(),
                instructor.getFirstName() + " " + instructor.getLastName(),
                instructor.getEmail(),
                YearMonth.from(payout.getMonth()).toString(),
                payout.getAmount(),
                payout.getReference(),
                DateTimeUtils.convertLocalDateTimeToString(payout.getPaidAt()),
                payout.getPaidBy(),
                PayoutAccountVM.fromModel(payout));
    }
}
