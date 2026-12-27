package com.backend.elearning.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.CouponPostVM;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
public class CouponServiceTest {

    private static final LocalDateTime START = LocalDateTime.of(2024, 9, 1, 10, 0);
    private static final LocalDateTime END = LocalDateTime.of(2024, 9, 2, 10, 0);

    @Mock
    private CouponRepository couponRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CouponUses couponUses;

    private CouponServiceImpl couponService;

    @BeforeEach
    void beforeEach() {
        couponService = new CouponServiceImpl(couponRepository, orderRepository, couponUses);
    }

    @Test
    void createCoupon_shouldReturnCouponVM_whenCouponIsCreatedSuccessfully() {
        // given
        CouponPostVM couponPostVM = new CouponPostVM("CODE123", 10, null, START, END);

        when(couponRepository.findByCodeAndId(couponPostVM.code(), null)).thenReturn(0L);

        Coupon savedCoupon = Coupon.builder()
                .id(1L)
                .discountPercent(couponPostVM.discountPercent())
                .code(couponPostVM.code())
                .startTime(START)
                .endTime(END)
                .build();

        when(couponRepository.saveAndFlush(any(Coupon.class))).thenReturn(savedCoupon);

        // when
        AdminCouponVM result = couponService.createCoupon(couponPostVM);

        // then
        assertEquals(savedCoupon.getId(), result.id());
        assertEquals(savedCoupon.getCode(), result.code());
        assertEquals(savedCoupon.getDiscountPercent(), result.discountPercent());
        verify(couponRepository, times(1)).saveAndFlush(any(Coupon.class));
    }

    @Test
    void createCoupon_shouldThrowDuplicateException_whenCouponCodeAlreadyExists() {
        // given
        CouponPostVM couponPostVM = new CouponPostVM("CODE123", 10, null, START, END);

        when(couponRepository.findByCodeAndId(couponPostVM.code(), null)).thenReturn(1L);

        // when & then
        assertThrows(ApplicationException.class, () -> couponService.createCoupon(couponPostVM));

        verify(couponRepository, never()).saveAndFlush(any(Coupon.class));
    }

    @Test
    void updateCoupon_shouldReturnUpdatedCouponVM_whenCouponIsUpdatedSuccessfully() {
        // given
        Long couponId = 1L;
        CouponPostVM couponPostVM = new CouponPostVM("NEWCODE", 15, null, START, END);

        Coupon existingCoupon = Coupon.builder()
                .id(couponId)
                .code("OLDCODE")
                .discountPercent(10)
                .startTime(LocalDateTime.of(2024, 8, 25, 10, 0))
                .endTime(LocalDateTime.of(2024, 8, 26, 10, 0))
                .build();

        Coupon updatedCoupon = Coupon.builder()
                .id(couponId)
                .code(couponPostVM.code())
                .discountPercent(couponPostVM.discountPercent())
                .startTime(START)
                .endTime(END)
                .build();

        when(couponRepository.findByCodeAndId(couponPostVM.code(), couponId)).thenReturn(0L);
        when(couponRepository.findByIdForUpdate(couponId)).thenReturn(Optional.of(existingCoupon));
        when(couponRepository.saveAndFlush(existingCoupon)).thenReturn(updatedCoupon);

        // when
        AdminCouponVM result = couponService.updateCoupon(couponPostVM, couponId);

        // then
        assertEquals(updatedCoupon.getId(), result.id());
        assertEquals(updatedCoupon.getCode(), result.code());
        assertEquals(updatedCoupon.getDiscountPercent(), result.discountPercent());
        verify(couponRepository, times(1)).saveAndFlush(existingCoupon);
    }

    @Test
    void deleteById_shouldDeleteCoupon_whenCouponHasNoOrders() {
        // given
        Long couponId = 1L;
        Coupon coupon = Coupon.builder().id(couponId).code("TESTCODE").build();

        when(couponRepository.findByIdForUpdate(couponId)).thenReturn(Optional.of(coupon));

        // when
        couponService.deleteById(couponId);

        // then
        verify(couponRepository, times(1)).delete(coupon);
    }

    @Test
    void deleteById_shouldThrowBadRequestException_whenCouponHasOrders() {
        // given
        Long couponId = 1L;
        Coupon coupon = Coupon.builder().id(couponId).code("TESTCODE").build();

        when(couponRepository.findByIdForUpdate(couponId)).thenReturn(Optional.of(coupon));
        when(orderRepository.existsByCouponId(couponId)).thenReturn(true);

        // when & then
        assertThrows(ApplicationException.class, () -> couponService.deleteById(couponId));
        verify(couponRepository, never()).delete(coupon); // Ensure delete is not called
    }
}
