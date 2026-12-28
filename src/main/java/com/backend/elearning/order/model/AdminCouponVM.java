package com.backend.elearning.order.model;

import java.time.Instant;

/** A coupon with the numbers that only admins may see. {@code maxUses} is null when there is no limit. */
public record AdminCouponVM(
        Long id,
        int discountPercent,
        String code,
        Instant startTime,
        Instant endTime,
        Integer maxUses,
        long usedCount) {

    public static AdminCouponVM fromModel(Coupon coupon, long usedCount) {
        return new AdminCouponVM(
                coupon.getId(),
                coupon.getDiscountPercent(),
                coupon.getCode(),
                coupon.getStartTime(),
                coupon.getEndTime(),
                coupon.getMaxUses(),
                usedCount);
    }
}
