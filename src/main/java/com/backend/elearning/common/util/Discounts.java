package com.backend.elearning.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Discounts {

    private static final int WHOLE = 100;

    /** Rounds the discount down to a whole dong, not the price. */
    public static long apply(long price, int percent) {
        return price - price * percent / WHOLE;
    }
}
