package com.backend.elearning.analytics.model;

public record Dashboard (
        long totalOrders,
        long totalReviews,
        long totalCourses,
        long totalStudents
) {
}
