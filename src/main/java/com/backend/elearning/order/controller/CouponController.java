package com.backend.elearning.order.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;
import com.backend.elearning.order.service.CouponService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @PostMapping("/admin/coupons")
    public ResponseEntity<ApiResponse<AdminCouponVM>> createCoupon(@Valid @RequestBody CouponPostVM couponPostVM) {
        AdminCouponVM coupon = couponService.createCoupon(couponPostVM);
        return ResponseEntity.ok(ApiResponse.success(coupon));
    }

    @PutMapping("/admin/coupons/{couponId}")
    public ResponseEntity<ApiResponse<AdminCouponVM>> updateCoupon(
            @Valid @RequestBody CouponPostVM couponPostVM, @PathVariable("couponId") Long couponId) {
        AdminCouponVM coupon = couponService.updateCoupon(couponPostVM, couponId);
        return ResponseEntity.ok(ApiResponse.success(coupon));
    }

    @GetMapping("/admin/coupons/paging")
    public ResponseEntity<ApiResponse<PageResponse<AdminCouponVM>>> getPageableCategory(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    int pageSize) {
        PageResponse<AdminCouponVM> pageableCoupons = couponService.getPageableCoupons(pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(pageableCoupons));
    }

    @DeleteMapping("/admin/coupons/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        couponService.deleteById(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/coupons/code/{code}")
    public ResponseEntity<ApiResponse<CouponVM>> getCourseById(@PathVariable("code") String code) {
        CouponVM couponVm = couponService.getByCode(code);
        return ResponseEntity.ok(ApiResponse.success(couponVm));
    }
}
