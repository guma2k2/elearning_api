package com.backend.elearning.order.model;

import java.time.Instant;

/** An earning as its instructor sees it, without the student and the order. */
public record EarningVM(
        String courseTitle, long finalPrice, int instructorPercent, long amount, Instant earnedAt, boolean paid) {

    /** For the query. */
    public EarningVM(String courseTitle, long finalPrice, int percent, long amount, Instant earnedAt, Long payoutId) {
        this(courseTitle, finalPrice, percent, amount, earnedAt, payoutId != null);
    }
}
