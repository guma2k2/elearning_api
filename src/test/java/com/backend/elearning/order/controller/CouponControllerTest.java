package com.backend.elearning.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.order.model.AdminCouponVM;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;
import com.backend.elearning.order.service.CouponService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = CouponController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class CouponControllerTest {
    private static final LocalDateTime START = LocalDateTime.of(2024, 9, 1, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2024, 9, 30, 23, 59, 59);

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CouponService couponService;

    @Test
    void createCoupon_ShouldReturnCreated_WhenCouponIsCreated() throws Exception {
        // Given
        CouponPostVM couponPostVM = new CouponPostVM("DISCOUNT20", 20, null, START, END, null);
        AdminCouponVM couponVM = new AdminCouponVM(
                1L,
                20,
                "DISCOUNT20",
                Instant.parse("2024-09-01T00:00:00Z"),
                Instant.parse("2024-09-30T23:59:59Z"),
                null,
                0);

        when(couponService.createCoupon(any(CouponPostVM.class))).thenReturn(couponVM);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/coupons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(couponPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1L))
                .andExpect(jsonPath("$.data.code").value("DISCOUNT20"))
                .andExpect(jsonPath("$.data.discount_percent").value(20));
    }

    @Test
    void updateCoupon_ShouldReturnOk_WhenCouponIsUpdated() throws Exception {
        // Given
        Long couponId = 1L;
        CouponPostVM couponPostVM = new CouponPostVM("DISCOUNT25", 25, null, START, END, null);
        AdminCouponVM updatedCouponVM = new AdminCouponVM(
                couponId,
                25,
                "DISCOUNT25",
                Instant.parse("2024-09-01T00:00:00Z"),
                Instant.parse("2024-09-30T23:59:59Z"),
                null,
                0);

        when(couponService.updateCoupon(any(CouponPostVM.class), eq(couponId))).thenReturn(updatedCouponVM);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/coupons/{couponId}", couponId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(couponPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(couponId))
                .andExpect(jsonPath("$.data.code").value("DISCOUNT25"))
                .andExpect(jsonPath("$.data.discount_percent").value(25));
    }

    @Test
    void getPageableCategory_ShouldReturnPageableCoupons_WhenValidRequest() throws Exception {
        // Given
        PageResponse<AdminCouponVM> pageableCoupons = new PageResponse<>(
                1,
                10,
                10,
                100,
                List.of(new AdminCouponVM(
                        1L,
                        20,
                        "DISCOUNT20",
                        Instant.parse("2024-09-01T00:00:00Z"),
                        Instant.parse("2024-09-30T23:59:59Z"),
                        null,
                        0)));

        when(couponService.getPageableCoupons(anyInt(), anyInt())).thenReturn(pageableCoupons);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/coupons/paging")
                        .param("pageNum", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(1L))
                .andExpect(jsonPath("$.data.content[0].code").value("DISCOUNT20"))
                .andExpect(jsonPath("$.data.total_elements").value(100));
    }

    @Test
    void deleteCoupon_ShouldReturnNoContent_WhenCouponIsDeleted() throws Exception {
        // Given
        Long couponId = 1L;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/coupons/{id}", couponId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(couponService).deleteById(couponId);
    }

    @Test
    void testGetCouponByCode() throws Exception {
        // Given
        String couponCode = "DISCOUNT2024";

        // Create a CouponVM object to return when couponService.getByCode() is called
        CouponVM couponVm = new CouponVM(
                1L, 20, couponCode, Instant.parse("2024-01-01T00:00:00Z"), Instant.parse("2024-12-31T23:59:59Z"));

        // Mock the couponService behavior
        when(couponService.getByCode(couponCode)).thenReturn(couponVm);

        // When
        ResultActions resultActions =
                mockMvc.perform(get("/api/v1/coupons/code/{code}", couponCode).contentType(MediaType.APPLICATION_JSON));

        // Then
        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(couponVm.id()))
                .andExpect(jsonPath("$.data.discount_percent").value(couponVm.discountPercent()))
                .andExpect(jsonPath("$.data.code").value(couponVm.code()))
                .andExpect(
                        jsonPath("$.data.start_time").value(couponVm.startTime().toString()))
                .andExpect(jsonPath("$.data.end_time").value(couponVm.endTime().toString()));
    }
}
