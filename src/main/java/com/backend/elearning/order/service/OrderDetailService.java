package com.backend.elearning.order.service;
import com.backend.elearning.order.model.Order;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.order.api.OrderCourseStatisticDto;
import com.backend.elearning.order.api.OrderStatisticDto;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderDetailService {
    List<CourseListGetVM> getTopCourseBestSeller(int limit);

    long countByInstructor(String email);

    List<OrderStatisticDto> findStatisticByYearAndEmail(int year, String email);

    List<OrderStatisticDto> findStatisticByMonthAndYearAndEmail(int month, int year, String email);

    List<OrderCourseStatisticDto> getStatisticByTime(LocalDateTime from, LocalDateTime to, String email);

    boolean existsByCourseId(Long courseId);
}
