package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.service.ContentUseCheck;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OrderUseCheck implements ContentUseCheck {

    OrderDetailRepository orderDetailRepository;
    CartRepository cartRepository;
    PromotionRepository promotionRepository;

    @Override
    public void requireCourseUnused(Long courseId) {
        if (orderDetailRepository.existsByCourseId(courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_ALREADY_PURCHASED, courseId);
        }
        if (cartRepository.existsByCourseId(courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_HAS_CARTS, courseId);
        }
        if (promotionRepository.existsByCoursesId(courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_IN_PROMOTION, courseId);
        }
    }
}
