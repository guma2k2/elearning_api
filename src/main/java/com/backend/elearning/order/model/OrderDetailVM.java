package com.backend.elearning.order.model;

import com.backend.elearning.course.model.CourseGetVM;

public record OrderDetailVM(Long id, CourseGetVM course, Long price, Long finalPrice) {

    public static OrderDetailVM fromModel(OrderDetail orderDetail, CourseGetVM course) {

        return new OrderDetailVM(orderDetail.getId(), course, orderDetail.getPrice(), orderDetail.getFinalPrice());
    }
}
