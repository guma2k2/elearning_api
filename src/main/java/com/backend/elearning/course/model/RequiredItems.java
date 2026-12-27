package com.backend.elearning.course.model;

import java.util.Set;

/** The visible items that a student has to finish. Quizzes without a question that can be graded are left out. */
public record RequiredItems(Set<Long> lectureIds, Set<Long> quizIds) {
    public int count() {
        return lectureIds.size() + quizIds.size();
    }
}
