package com.backend.elearning.classroom.model;

import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;
import com.backend.elearning.common.util.DateTimeUtils;

public record ReviewClassroomVM (Long id,
                                 String content,
                                 int ratingStar,
                                 UserGetVM student,
                                 String createdAt,
                                 String updatedAt,
                                 boolean status
){

    public static ReviewClassroomVM fromModel(ReviewClassroom review) {
        Student student = review.getStudent();
        String createdAt = review.getCreatedAt() != null ?
                DateTimeUtils.convertLocalDateTimeToString(review.getCreatedAt()) : "";
        String updatedAt = review.getUpdatedAt() != null ?
                DateTimeUtils.convertLocalDateTimeToString(review.getUpdatedAt()) : "";
        return new ReviewClassroomVM(review.getId(), review.getContent(), review.getRatingStar(),
                UserGetVM.fromModelStudent(student), createdAt, updatedAt, review.isStatus());
    }
}
