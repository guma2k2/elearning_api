package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.AdminOrderVM;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderStatusVM;
import com.backend.elearning.order.model.OrderVM;
import java.util.List;
import java.util.UUID;

public interface OrderService {
    UUID createOrder(OrderPostDto orderPostDto);

    List<OrderVM> findAllByUserId();

    List<OrderVM> findAllByUserIdAndStatus(EOrderStatus status);

    /** Returns the status of an order of the current student. */
    OrderStatusVM getOrderStatus(UUID orderId);

    /** Admins can only cancel an unpaid order. */
    void updateOrderStatus(UUID orderId, OrderStatusPostVM orderStatusPostVM);

    PageResponse<AdminOrderVM> getPageableOrders(
            int pageNum, int pageSize, UUID orderId, EOrderStatus status, String date);

    long findTotalOrders();
}
