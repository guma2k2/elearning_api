package com.backend.elearning.identity.model;

import java.math.BigDecimal;
import java.util.List;
import org.apache.commons.math3.dfp.DfpField;

public record UserProfileVM(
        Long id,
        String fullName,
        String photo,
        Double averageRating,
        int numberOfReview,
        int numberOfStudent,
        int numberOfCourse,
        List<?> courses) {

    public static UserProfileVM fromModel(
            User user,
            Double averageRating,
            int numberOfReview,
            int numberOfStudent,
            int numberOfCourse,
            List<?> courses) {
        String fullName = user.getFirstName() + " " + user.getLastName();

        Double newAvgRating = BigDecimal.valueOf(averageRating)
                .setScale(1, DfpField.RoundingMode.ROUND_HALF_UP.ordinal())
                .doubleValue();
        return new UserProfileVM(
                user.getId(),
                fullName,
                user.getPhoto(),
                newAvgRating,
                numberOfReview,
                numberOfStudent,
                numberOfCourse,
                courses);
    }
}
