package com.backend.elearning.analytics.internal;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Keys of the texts in {@code resources/messages}. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StatisticText {

    public static final String MONTH = "statistic.month";
    public static final String DAY = "statistic.day";
    public static final String SHEET = "statistic.sheet";

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Title {
        public static final String NUMBER = "statistic.title.number";
        public static final String PERIOD = "statistic.title.period";
        public static final String COURSE = "statistic.title.course";
        public static final String QUANTITY = "statistic.title.quantity";
        public static final String TOTAL = "statistic.title.total";
    }
}
