package com.backend.elearning.order.model;

import java.time.Instant;

public record CouponVM(Long id, int discountPercent, String code, Instant startTime, Instant endTime) {

    public static CouponVM fromModel(Coupon coupon) {
        return new CouponVM(
                coupon.getId(),
                coupon.getDiscountPercent(),
                coupon.getCode(),
                coupon.getStartTime(),
                coupon.getEndTime());
    }
}
