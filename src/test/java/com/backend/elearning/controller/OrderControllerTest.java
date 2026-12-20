package com.backend.elearning.controller;
import com.backend.elearning.order.controller.OrderController;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderDetailVM;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderVM;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.order.service.OrderService;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.common.security.JWTUtil;
import org.springframework.security.core.userdetails.UserDetailsService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Arrays;
import java.util.Collections;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = OrderController.class,
        excludeAutoConfiguration = {
                UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class
        }
)
public class OrderControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private  OrderDetailService orderDetailService;

    @Test
    void createOrder_ShouldReturnOrderId_WhenOrderCreated() throws Exception {
        // Given
        OrderPostDto orderPostDto = new OrderPostDto(
                "COUPON123",
                Arrays.asList(new OrderDetailPostDto(1L, 100L), new OrderDetailPostDto(2L, 200L))
        );
        Long orderId = 1L;

        when(orderService.createOrder(orderPostDto)).thenReturn(orderId);

        // When & Then
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderPostDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(orderId));
    }

//    @Test
//    void updateOrderStatus_ShouldReturnNoContent_WhenStatusUpdated() throws Exception {
//        // Given
//        Long orderId = 1L;
//        String status = "Shipped";
//
//        doNothing().when(orderService).updateOrderStatus(orderId, status);
//
//        // When & Then
//        mockMvc.perform(put("/api/v1/orders/{orderId}/status/{orderStatus}", orderId, status))
//                .andExpect(status().isOk());
//    }

//    @Test
//    void getPageableOrders_ShouldReturnPagedOrders_WhenValidParams() throws Exception {
//        // Given
//        int pageNum = 1;
//        int pageSize = 10;
//        Long orderId = 1L;
//
//        OrderVM orderVM = new OrderVM(
//                1L, "studentName", "COUPON123", "2024-08-29T10:00:00Z", "Processing",
//                Arrays.asList(new OrderDetailVM(
//                        1L, new CourseGetVM(1L, "Course Title", "Course Headline", "Course Description", "Beginner", "imageUrl"), 100L
//                )), 100L
//        );
//
//        PageResponse<OrderVM> PageResponse = new PageResponse<>();
//        PageResponse.setPageNum(pageNum);
//        PageResponse.setPageSize(pageSize);
//        PageResponse.setTotalElements(1L);
//        PageResponse.setTotalPages(1);
//        PageResponse.setContent(Collections.singletonList(orderVM));
//
//        when(orderService.getPageableOrders(pageNum, pageSize, EOrderStatus.PENDING, orderId, "")).thenReturn(PageResponse);
//
//        // When & Then
//        mockMvc.perform(get("/api/v1/admin/orders/paging")
//                        .param("pageNum", String.valueOf(pageNum))
//                        .param("pageSize", String.valueOf(pageSize))
//                        .param("orderId", String.valueOf(orderId)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.data.content[0].id").value(1))
//                .andExpect(jsonPath("$.data.content[0].student").value("studentName"))
//                .andExpect(jsonPath("$.data.content[0].coupon").value("COUPON123"))
//                .andExpect(jsonPath("$.data.content[0].created_at").value("2024-08-29T10:00:00Z"))
//                .andExpect(jsonPath("$.data.content[0].status").value("Processing"))
//                .andExpect(jsonPath("$.data.content[0].total_price").value(100L))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].id").value(1))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.id").value(1))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.title").value("Course Title"))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.headline").value("Course Headline"))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.description").value("Course Description"))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.level").value("Beginner"))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].course.image").value("imageUrl"))
//                .andExpect(jsonPath("$.data.content[0].order_details[0].price").value(100L));
//    }

}
