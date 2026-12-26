package com.backend.elearning.course.service;

/**
 * Keeps content that students have used from being deleted. Implemented by the modules that own the students' data,
 * because the course module cannot call them. Each method throws when the content is in use.
 */
public interface ContentUseCheck {

    default void requireLectureUnused(Long lectureId) {}

    default void requireQuizUnused(Long quizId) {}

    default void requireCourseUnused(Long courseId) {}
}
