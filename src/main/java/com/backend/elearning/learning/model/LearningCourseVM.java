package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.review.model.ReviewGetVM;

public record LearningCourseVM(
        Long id,
        ReviewGetVM review,
        CourseListGetVM course,
        int percentFinished
) {
}
