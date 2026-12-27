package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;

public interface CouponService {
    AdminCouponVM createCoupon(CouponPostVM couponPostVM);

    CouponVM getByCode(String code);

    PageResponse<AdminCouponVM> getPageableCoupons(int pageNum, int pageSize);

    AdminCouponVM updateCoupon(CouponPostVM couponPostVM, Long couponId);

    void deleteById(Long couponId);
}
