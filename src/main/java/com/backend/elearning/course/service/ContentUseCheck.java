package com.backend.elearning.course.service;

/**
 * Keeps a course that students have used from being deleted. Implemented by the modules that own the students' data,
 * because the course module cannot call them. Throws when the course is in use.
 */
public interface ContentUseCheck {

    void requireCourseUnused(Long courseId);
}
