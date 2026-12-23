package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;

public interface CouponService {
    CouponVM createCoupon(CouponPostVM couponPostVM);

    CouponVM getByCode(String code);

    PageResponse<CouponVM> getPageableCoupons(int pageNum, int pageSize);

    CouponVM updateCoupon(CouponPostVM couponPostVM, Long couponId);

    void deleteById(Long couponId);
}
