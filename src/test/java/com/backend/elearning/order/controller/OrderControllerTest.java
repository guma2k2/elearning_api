package com.backend.elearning.order.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.order.model.AdminOrderVM;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderDetailVM;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.order.service.OrderService;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = OrderController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class OrderControllerTest {

    private static final UUID ORDER_ID = UUID.fromString("01a2b656-d650-7c44-9d0a-3f6b2e81c7d5");

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderDetailService orderDetailService;

    @Test
    void createOrder_ShouldReturnOrderId_WhenOrderCreated() throws Exception {
        // Given
        OrderPostDto orderPostDto =
                new OrderPostDto("COUPON123", Arrays.asList(new OrderDetailPostDto(1L), new OrderDetailPostDto(2L)));

        when(orderService.createOrder(orderPostDto)).thenReturn(ORDER_ID);

        // When & Then
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderPostDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(ORDER_ID.toString()));
    }

    @Test
    void updateOrderStatus_ShouldReturnNoContent_WhenStatusUpdated() throws Exception {
        OrderStatusPostVM request = new OrderStatusPostVM(EOrderStatus.FAILURE, "Payment rejected");

        mockMvc.perform(put("/api/v1/admin/orders/{orderId}/status", ORDER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(orderService).updateOrderStatus(ORDER_ID, request);
    }

    @Test
    void getPageableOrders_ShouldReturnPagedOrders_WhenValidParams() throws Exception {
        CourseGetVM course =
                new CourseGetVM(1L, "Course Title", "Course Headline", "Course Description", "Beginner", "imageUrl");
        AdminOrderVM order = new AdminOrderVM(
                ORDER_ID,
                "student@example.com",
                "COUPON123",
                Instant.parse("2024-08-29T10:00:00Z"),
                "PENDING",
                null,
                null,
                List.of(new OrderDetailVM(1L, course, 100L, 90L)),
                100L);
        when(orderService.getPageableOrders(0, 10, ORDER_ID, EOrderStatus.PENDING, null, null, null))
                .thenReturn(new PageResponse<>(0, 10, 1, 1L, List.of(order)));

        mockMvc.perform(get("/api/v1/admin/orders/paging")
                        .param("pageNum", "0")
                        .param("pageSize", "10")
                        .param("orderId", ORDER_ID.toString())
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.content[0].student").value("student@example.com"))
                .andExpect(jsonPath("$.data.content[0].coupon").value("COUPON123"))
                .andExpect(jsonPath("$.data.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.data.content[0].total_price").value(100))
                .andExpect(jsonPath("$.data.content[0].order_details[0].course.title")
                        .value("Course Title"))
                .andExpect(jsonPath("$.data.content[0].order_details[0].price").value(100));
    }
}
