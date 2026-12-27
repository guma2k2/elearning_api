package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.time.LocalDateTime;

/** An earning as its instructor sees it, without the student and the order. */
public record EarningVM(
        String courseTitle, long finalPrice, int instructorPercent, long amount, String earnedAt, boolean paid) {

    /** For the query. */
    public EarningVM(
            String courseTitle, long finalPrice, int percent, long amount, LocalDateTime earnedAt, Long payoutId) {
        this(
                courseTitle,
                finalPrice,
                percent,
                amount,
                DateTimeUtils.convertLocalDateTimeToString(earnedAt),
                payoutId != null);
    }
}
