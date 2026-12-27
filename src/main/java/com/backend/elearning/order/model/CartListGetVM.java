package com.backend.elearning.order.model;

import com.backend.elearning.course.model.CourseListGetVM;

public record CartListGetVM(Long id, CourseListGetVM course, boolean buyLater, ECartAvailability availability) {}
