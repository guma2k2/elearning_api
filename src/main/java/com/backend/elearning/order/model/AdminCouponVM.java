package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;

/** A coupon with the numbers that only admins may see. {@code maxUses} is null when there is no limit. */
public record AdminCouponVM(
        Long id, int discountPercent, String code, String startTime, String endTime, Integer maxUses, long usedCount) {

    public static AdminCouponVM fromModel(Coupon coupon, long usedCount) {
        return new AdminCouponVM(
                coupon.getId(),
                coupon.getDiscountPercent(),
                coupon.getCode(),
                DateTimeUtils.convertLocalDateTimeToString(coupon.getStartTime()),
                DateTimeUtils.convertLocalDateTimeToString(coupon.getEndTime()),
                coupon.getMaxUses(),
                usedCount);
    }
}
