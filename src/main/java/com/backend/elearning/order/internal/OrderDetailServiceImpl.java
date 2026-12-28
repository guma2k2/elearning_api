package com.backend.elearning.order.internal;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.order.api.CourseRevenueDto;
import com.backend.elearning.order.api.DailyRevenueDto;
import com.backend.elearning.order.service.OrderDetailService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderDetailServiceImpl implements OrderDetailService {

    private final OrderDetailRepository orderDetailRepository;

    private static int pageNum = 0;
    private static int pageSize = 15;
    private final CourseService courseService;

    public OrderDetailServiceImpl(OrderDetailRepository orderDetailRepository, CourseService courseService) {
        this.orderDetailRepository = orderDetailRepository;
        this.courseService = courseService;
    }

    @Override
    @Cacheable(OrderCacheConfig.BEST_SELLERS)
    public List<CourseListGetVM> getTopCourseBestSeller(int limit) {
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Long> bestSellerCourses = orderDetailRepository.getBestSellerCourses(pageable);
        List<Long> courseIds = bestSellerCourses.getContent();
        Map<Long, CourseListGetVM> courses = courseService.getCourseListGetVMsByIds(courseIds);
        return courseIds.stream().map(courses::get).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countOrdersWithSales(@Nullable String instructorEmail) {
        return orderDetailRepository.countOrdersWithSales(instructorEmail);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DailyRevenueDto> findDailyRevenue(
            LocalDate start, LocalDate end, ZoneId zone, @Nullable String instructorEmail) {
        Instant[] laterDays = start.plusDays(1)
                .datesUntil(end)
                .map(day -> day.atStartOfDay(zone).toInstant())
                .toArray(Instant[]::new);
        return orderDetailRepository
                .findDailyRevenue(
                        start.atStartOfDay(zone).toInstant(),
                        end.atStartOfDay(zone).toInstant(),
                        laterDays,
                        instructorEmail)
                .stream()
                .map(day -> new DailyRevenueDto(start.plusDays(day.getDayNumber()), day.getTotal()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourseRevenueDto> findCourseRevenue(Instant start, Instant end, @Nullable String instructorEmail) {
        return orderDetailRepository.findCourseRevenue(start, end, instructorEmail);
    }

    @Override
    public boolean existsByCourseId(Long courseId) {
        return !orderDetailRepository.findByCourseId(courseId).isEmpty();
    }
}
