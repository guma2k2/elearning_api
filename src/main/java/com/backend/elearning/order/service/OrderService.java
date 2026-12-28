package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.AdminOrderVM;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderStatusVM;
import com.backend.elearning.order.model.OrderVM;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface OrderService {
    UUID createOrder(OrderPostDto orderPostDto);

    List<OrderVM> findAllByUserId();

    List<OrderVM> findAllByUserIdAndStatus(EOrderStatus status);

    /** Returns the status of an order of the current student. */
    OrderStatusVM getOrderStatus(UUID orderId);

    /** Admins can only cancel an unpaid order. */
    void updateOrderStatus(UUID orderId, OrderStatusPostVM orderStatusPostVM);

    /**
     * Returns the orders that were created from the first until the whole last second. Each limit can be left out.
     *
     * @param timezone of the limits, or the time zone of the admin's account when null
     */
    PageResponse<AdminOrderVM> getPageableOrders(
            int pageNum,
            int pageSize,
            @Nullable UUID orderId,
            @Nullable EOrderStatus status,
            @Nullable LocalDateTime from,
            @Nullable LocalDateTime to,
            @Nullable String timezone);
}
