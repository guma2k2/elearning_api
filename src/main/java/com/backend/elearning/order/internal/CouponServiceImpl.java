package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.util.LocalTimes;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;
import com.backend.elearning.order.service.CouponService;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class CouponServiceImpl implements CouponService {

    private final CouponRepository couponRepository;
    private final OrderRepository orderRepository;
    private final CouponUses couponUses;
    private final StaffTimeZones staffTimeZones;

    @Override
    @Transactional
    public AdminCouponVM createCoupon(CouponPostVM couponPostVM) {
        log.info("received couponPostVM: {}", couponPostVM);
        return AdminCouponVM.fromModel(save(new Coupon(), couponPostVM), 0);
    }

    @Override
    @Transactional(readOnly = true)
    public CouponVM getByCode(String code) {
        log.info("received code of coupon service: {}", code);
        return CouponVM.fromModel(couponUses.findUsable(code));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminCouponVM> getPageableCoupons(int pageNum, int pageSize) {
        log.info("received pageNum: {}, pageSize: {}", pageNum, pageSize);
        // By id, because coupons from before created_at was added have none.
        Page<Coupon> coupons = couponRepository.findAll(
                PageRequest.of(pageNum, pageSize, Sort.by("id").descending()));
        Map<Long, Long> uses = orderRepository
                .countCouponUses(coupons.map(Coupon::getId).getContent())
                .stream()
                .collect(Collectors.toMap(CouponUseCount::couponId, CouponUseCount::count));
        return PageResponse.from(
                coupons,
                coupons.map(coupon -> AdminCouponVM.fromModel(coupon, uses.getOrDefault(coupon.getId(), 0L)))
                        .getContent());
    }

    @Override
    @Transactional
    public AdminCouponVM updateCoupon(CouponPostVM couponPostVM, Long couponId) {
        log.info("received couponPostVM: {}", couponPostVM);
        Coupon coupon = save(findForUpdate(couponId), couponPostVM);
        long uses = orderRepository.countCouponUses(List.of(couponId)).stream()
                .mapToLong(CouponUseCount::count)
                .sum();
        return AdminCouponVM.fromModel(coupon, uses);
    }

    @Override
    @Transactional
    public void deleteById(Long couponId) {
        log.info("received couponId: {}", couponId);
        // Locked first, so an order that is using the coupon right now is seen below.
        Coupon coupon = findForUpdate(couponId);
        if (orderRepository.existsByCouponId(couponId)) {
            throw new ApplicationException(ErrorCode.COUPON_HAS_ORDERS);
        }
        couponRepository.delete(coupon);
    }

    private Coupon findForUpdate(Long couponId) {
        return couponRepository
                .findByIdForUpdate(couponId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COUPON_NOT_FOUND, couponId));
    }

    private Coupon save(Coupon coupon, CouponPostVM couponPostVM) {
        String code = Coupon.normalizeCode(couponPostVM.code());
        if (couponRepository.findByCodeAndId(code, coupon.getId()) > 0) {
            throw new ApplicationException(ErrorCode.COUPON_CODE_DUPLICATED, code);
        }
        ZoneId zone = staffTimeZones.ofRequest(couponPostVM.timezone());
        Instant start = LocalTimes.toInstant(couponPostVM.startTime(), zone);
        Instant end = LocalTimes.toInstant(couponPostVM.endTime(), zone);
        if (!start.isBefore(end)) {
            throw new ApplicationException(ErrorCode.COUPON_INVALID_DATE_RANGE);
        }
        coupon.setCode(code);
        coupon.setDiscountPercent(couponPostVM.discountPercent());
        coupon.setMaxUses(couponPostVM.maxUses());
        coupon.setStartTime(start);
        coupon.setEndTime(end);
        try {
            return couponRepository.saveAndFlush(coupon);
        } catch (DataIntegrityViolationException _) {
            // Another request took the code after the check above.
            throw new ApplicationException(ErrorCode.COUPON_CODE_DUPLICATED, code);
        }
    }
}
