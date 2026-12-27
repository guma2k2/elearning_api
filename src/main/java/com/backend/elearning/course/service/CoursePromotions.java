package com.backend.elearning.course.service;

import java.util.Collection;
import java.util.Map;

/**
 * Tells which courses are on promotion right now. Implemented by the module that owns promotions, because the course
 * module cannot call it.
 */
public interface CoursePromotions {

    /** Returns the discount percentage by course id. Courses without a running promotion are left out. */
    Map<Long, Integer> findRunningDiscounts(Collection<Long> courseIds);
}
