package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;

public record CouponVM(Long id, int discountPercent, String code, String startTime, String endTime) {

    public static CouponVM fromModel(Coupon coupon) {
        String start =
                coupon.getStartTime() != null ? DateTimeUtils.convertLocalDateTimeToString(coupon.getStartTime()) : "";
        String end = coupon.getEndTime() != null ? DateTimeUtils.convertLocalDateTimeToString(coupon.getEndTime()) : "";
        return new CouponVM(coupon.getId(), coupon.getDiscountPercent(), coupon.getCode(), start, end);
    }
}
