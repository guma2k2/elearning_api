package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.review.model.ReviewGetVM;
import java.time.LocalDateTime;

/** {@code certificateCode} is null unless the status is {@code ISSUED}. */
public record LearningCourseVM(
        Long id,
        ReviewGetVM review,
        CourseListGetVM course,
        int percentFinished,
        LocalDateTime enrolledAt,
        CertificateStatus certificateStatus,
        String certificateCode) {}
