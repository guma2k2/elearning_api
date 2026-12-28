package com.backend.elearning.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.CouponPostVM;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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

    @Mock
    private StaffTimeZones staffTimeZones;

    private CouponServiceImpl couponService;

    @BeforeEach
    void beforeEach() {
        couponService = new CouponServiceImpl(couponRepository, orderRepository, couponUses, staffTimeZones);
    }

    @Test
    void createCoupon_shouldReturnCouponVM_whenCouponIsCreatedSuccessfully() {
        // given
        CouponPostVM couponPostVM = new CouponPostVM("CODE123", 10, null, START, END, null);

        when(couponRepository.findByCodeAndId(couponPostVM.code(), null)).thenReturn(0L);
        when(staffTimeZones.ofRequest(null)).thenReturn(ZoneOffset.UTC);

        Coupon savedCoupon = Coupon.builder()
                .id(1L)
                .discountPercent(couponPostVM.discountPercent())
                .code(couponPostVM.code())
                .startTime(START.toInstant(ZoneOffset.UTC))
                .endTime(END.toInstant(ZoneOffset.UTC))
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
        CouponPostVM couponPostVM = new CouponPostVM("CODE123", 10, null, START, END, null);

        when(couponRepository.findByCodeAndId(couponPostVM.code(), null)).thenReturn(1L);

        // when & then
        assertThrows(ApplicationException.class, () -> couponService.createCoupon(couponPostVM));

        verify(couponRepository, never()).saveAndFlush(any(Coupon.class));
    }

    @Test
    void updateCoupon_shouldReturnUpdatedCouponVM_whenCouponIsUpdatedSuccessfully() {
        // given
        Long couponId = 1L;
        CouponPostVM couponPostVM = new CouponPostVM("NEWCODE", 15, null, START, END, null);

        Coupon existingCoupon = Coupon.builder()
                .id(couponId)
                .code("OLDCODE")
                .discountPercent(10)
                .startTime(Instant.parse("2024-08-25T10:00:00Z"))
                .endTime(Instant.parse("2024-08-26T10:00:00Z"))
                .build();

        Coupon updatedCoupon = Coupon.builder()
                .id(couponId)
                .code(couponPostVM.code())
                .discountPercent(couponPostVM.discountPercent())
                .startTime(START.toInstant(ZoneOffset.UTC))
                .endTime(END.toInstant(ZoneOffset.UTC))
                .build();

        when(couponRepository.findByCodeAndId(couponPostVM.code(), couponId)).thenReturn(0L);
        when(staffTimeZones.ofRequest(null)).thenReturn(ZoneOffset.UTC);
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
