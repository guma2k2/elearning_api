package com.backend.elearning.order.service;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderVM;

import com.backend.elearning.common.response.PageResponse;

import java.util.List;

public interface OrderService {
    Long createOrder(OrderPostDto orderPostDto);
    List<OrderVM> findAllByUserId();

    List<OrderVM> findAllByUserIdAndStatus(EOrderStatus status);

    void updateOrderStatus(Long orderId, OrderStatusPostVM orderStatusPostVM);
    PageResponse<OrderVM> getPageableOrders(int pageNum, int pageSize, Long orderId, EOrderStatus status, String date);

    long findTotalOrders();
}
