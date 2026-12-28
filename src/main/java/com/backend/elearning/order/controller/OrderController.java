package com.backend.elearning.order.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.order.model.AdminOrderVM;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderStatusVM;
import com.backend.elearning.order.model.OrderVM;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.order.service.OrderService;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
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
public class OrderController {

    private final OrderService orderService;

    private final OrderDetailService orderDetailService;

    public OrderController(OrderService orderService, OrderDetailService orderDetailService) {
        this.orderService = orderService;
        this.orderDetailService = orderDetailService;
    }

    @PostMapping("/orders")
    public ResponseEntity<ApiResponse<UUID>> createOrder(@Valid @RequestBody OrderPostDto orderPostDto) {
        UUID orderId = orderService.createOrder(orderPostDto);
        return ResponseEntity.ok(ApiResponse.success(orderId));
    }

    @PutMapping("/admin/orders/{orderId}/status")
    public ResponseEntity<ApiResponse<Void>> updateOrderStatus(
            @PathVariable("orderId") UUID orderId, @Valid @RequestBody OrderStatusPostVM status) {
        orderService.updateOrderStatus(orderId, status);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/admin/orders/paging")
    public ResponseEntity<ApiResponse<PageResponse<AdminOrderVM>>> getPageableCategory(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE) int pageSize,
            @RequestParam(value = "orderId", required = false) UUID orderId,
            @RequestParam(value = "status", required = false) EOrderStatus status,
            @RequestParam(value = "from", required = false) LocalDateTime from,
            @RequestParam(value = "to", required = false) LocalDateTime to,
            @RequestParam(value = "timezone", required = false) @KnownTimeZone String timezone) {
        PageResponse<AdminOrderVM> PageResponse =
                orderService.getPageableOrders(pageNum, pageSize, orderId, status, from, to, timezone);
        return ResponseEntity.ok(ApiResponse.success(PageResponse));
    }

    @GetMapping("/orders/user")
    public ResponseEntity<ApiResponse<List<OrderVM>>> findAllByUserId() {
        List<OrderVM> orderVMS = orderService.findAllByUserId();
        return ResponseEntity.ok(ApiResponse.success(orderVMS));
    }

    @GetMapping("/orders/user/status/{status}")
    public ResponseEntity<ApiResponse<List<OrderVM>>> findAllByUserId(@PathVariable("status") EOrderStatus status) {
        List<OrderVM> orders = orderService.findAllByUserIdAndStatus(status);
        return ResponseEntity.ok(ApiResponse.success(orders));
    }

    @GetMapping("/orders/{orderId}/status")
    public ResponseEntity<ApiResponse<OrderStatusVM>> getOrderStatus(@PathVariable("orderId") UUID orderId) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getOrderStatus(orderId)));
    }

    @GetMapping("/orders/beseller-courses")
    public ResponseEntity<ApiResponse<List<CourseListGetVM>>> get10BestSellerProducts() {
        List<CourseListGetVM> courseListGetVMS = orderDetailService.getTopCourseBestSeller(10);
        return ResponseEntity.ok(ApiResponse.success(courseListGetVMS));
    }
}
