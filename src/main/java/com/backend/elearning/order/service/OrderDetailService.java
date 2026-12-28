package com.backend.elearning.order.service;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.order.api.CourseRevenueDto;
import com.backend.elearning.order.api.DailyRevenueDto;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.jspecify.annotations.Nullable;

public interface OrderDetailService {
    List<CourseListGetVM> getTopCourseBestSeller(int limit);

    /**
     * Counts the successful orders with at least one sale. A course that the student already had is not a sale.
     *
     * @param instructorEmail only counts the courses of this instructor, or everyone's when null
     */
    long countOrdersWithSales(@Nullable String instructorEmail);

    /**
     * Returns the revenue of the days with sales, by the day on which the orders succeeded in the time zone.
     *
     * @param end not included
     */
    List<DailyRevenueDto> findDailyRevenue(
            LocalDate start, LocalDate end, ZoneId zone, @Nullable String instructorEmail);

    /**
     * Returns the courses with sales, the highest revenue first.
     *
     * @param end not included
     */
    List<CourseRevenueDto> findCourseRevenue(Instant start, Instant end, @Nullable String instructorEmail);

    boolean existsByCourseId(Long courseId);
}
