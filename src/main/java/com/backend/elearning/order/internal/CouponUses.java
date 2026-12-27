package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.service.PaymentService;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

/** Decides whether a coupon can still be used. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouponUses {

    CouponRepository couponRepository;
    OrderRepository orderRepository;
    PaymentService paymentService;
    VietnamClock clock;

    /** Only a preview, because it does not know the student and another order can take the last use. */
    public Coupon findUsable(String code) {
        Coupon coupon = couponRepository
                .findByCode(Coupon.normalizeCode(code))
                .orElseThrow(() -> new ApplicationException(ErrorCode.COUPON_NOT_FOUND, code));
        requireRunning(coupon);
        requireUsesLeft(coupon, null);
        return coupon;
    }

    /** Nobody else can use the coupon until the transaction ends. The caller must have locked the student. */
    public Coupon findUsableForUpdate(String code, Long studentId) {
        Coupon coupon = couponRepository
                .findByCodeForUpdate(Coupon.normalizeCode(code))
                .orElseThrow(() -> new ApplicationException(ErrorCode.COUPON_NOT_FOUND, code));
        requireRunning(coupon);
        if (isUsedBy(studentId, coupon)) {
            throw new ApplicationException(ErrorCode.COUPON_ALREADY_USED, coupon.getCode());
        }
        // The student's own orders are left out: none is paid, so the new order replaces them.
        requireUsesLeft(coupon, studentId);
        return coupon;
    }

    private boolean isUsedBy(Long studentId, Coupon coupon) {
        List<Order> orders = orderRepository.findByStudentIdAndCouponId(studentId, coupon.getId());
        return orders.stream().anyMatch(order -> order.getStatus() == EOrderStatus.SUCCESS)
                // An order becomes successful shortly after its payment.
                || !paymentService
                        .findPaidOrderIdsForUpdate(
                                orders.stream().map(Order::getId).toList())
                        .isEmpty();
    }

    private void requireRunning(Coupon coupon) {
        if (!coupon.isRunningAt(clock.now())) {
            throw new ApplicationException(ErrorCode.COUPON_EXPIRED, coupon.getCode());
        }
    }

    private void requireUsesLeft(Coupon coupon, Long exceptStudentId) {
        if (coupon.getMaxUses() != null
                && orderRepository.countCouponUses(coupon.getId(), exceptStudentId) >= coupon.getMaxUses()) {
            throw new ApplicationException(ErrorCode.COUPON_USED_UP, coupon.getCode());
        }
    }
}
