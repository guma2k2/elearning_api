package com.backend.elearning.course.model;

import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserProfileVM;
import java.time.Instant;
import java.util.List;

public record CourseVM(
        Long id,
        String title,
        String headline,
        String slug,
        String[] objectives,
        String[] requirements,
        String[] targetAudiences,
        String description,
        String level,
        String image,
        Instant createdAt,
        Instant updatedAt,
        boolean free,
        Long price,
        Long discountedPrice,
        String status,
        Integer categoryId,
        int ratingCount,
        double averageRating,
        int totalLectureCourse,
        String totalDurationCourse,
        String createdBy,
        List<SectionVM> sections,
        UserProfileVM user,
        boolean learning,
        String breadcrumb,
        String reason) {

    public static CourseVM fromModel(
            Course course,
            List<SectionVM> sections,
            int ratingCount,
            double averageRating,
            int totalLectureCourse,
            String totalDurationCourse,
            UserProfileVM userProfileVM,
            boolean learning,
            Long discountedPrice,
            String reason) {
        String level = course.getLevel() != null ? course.getLevel().toString() : "";
        String categoryChildName = course.getCategory().getName();
        String categoryParentName = course.getCategory().getParent() != null
                ? course.getCategory().getParent().getName()
                : "";
        String breadcrumb = categoryParentName.concat("-").concat(categoryChildName);
        User user = course.getUser();
        String createdBy = user.getFirstName() + " " + user.getLastName();
        Long price = course.getPrice() != null ? course.getPrice() : 0L;
        Long checkedDiscountedPrice = discountedPrice != null ? discountedPrice : 0L;

        return new CourseVM(
                course.getId(),
                course.getTitle(),
                course.getHeadline(),
                course.getSlug(),
                course.getObjectives(),
                course.getRequirements(),
                course.getTargetAudiences(),
                course.getDescription(),
                level,
                course.getImageId(),
                course.getCreatedAt(),
                course.getUpdatedAt(),
                course.isFree(),
                price,
                checkedDiscountedPrice,
                course.getStatus().name(),
                course.getCategory().getId(),
                ratingCount,
                averageRating,
                totalLectureCourse,
                totalDurationCourse,
                createdBy,
                sections,
                userProfileVM,
                learning,
                breadcrumb,
                reason);
    }
}
