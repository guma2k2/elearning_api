package com.backend.elearning.order.internal;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.order.api.OrderCourseStatisticDto;
import com.backend.elearning.order.api.OrderStatisticDto;

import com.backend.elearning.order.internal.OrderDetailRepository;
import com.backend.elearning.order.service.OrderDetailService;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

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
        // convert id to list of CourseListGetVM
        List<CourseListGetVM> courseListGetVMS = courseIds.stream().map(id -> courseService.getCourseListGetVMById(id)).toList();
        return courseListGetVMS;
    }

    @Override
    public long countByInstructor(String email) {
        return orderDetailRepository.countByInstructor(email);
    }

    @Override
    public List<OrderStatisticDto> findStatisticByYearAndEmail(int year, String email) {
        return orderDetailRepository.findByYearAndEmail(year, email);
    }

    @Override
    public List<OrderStatisticDto> findStatisticByMonthAndYearAndEmail(int month, int year, String email) {
        return orderDetailRepository.findByMonthAndYearAndEmail(month, year, email);
    }

    @Override
    public List<OrderCourseStatisticDto> getStatisticByTime(LocalDateTime from, LocalDateTime to, String email) {
        return orderDetailRepository.getStatisticByTime(from, to, email);
    }

    @Override
    public boolean existsByCourseId(Long courseId) {
        return !orderDetailRepository.findByCourseId(courseId).isEmpty();
    }
}
