package com.backend.elearning.learning.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.service.ContentUseCheck;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Runs before the check of the order module, so that enrolled students are reported first. */
@Component
@Order(1)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningUseCheck implements ContentUseCheck {

    LearningCourseRepository learningCourseRepository;

    @Override
    public void requireCourseUnused(Long courseId) {
        if (learningCourseRepository.existsByCourseId(courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_HAS_STUDENTS, courseId);
        }
    }
}
