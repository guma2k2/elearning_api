package com.backend.elearning.course.model;

public record CourseLearningVm(
        CourseVM course, Long sectionId, Long curriculumId, Integer secondWatched, String type) {}
