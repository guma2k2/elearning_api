package com.backend.elearning.review.model;

import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import java.time.Instant;

/** A review as anyone may see it: without the student's email and without the reason of an earlier refusal. */
public record PublicReviewVM(
        Long id,
        String content,
        int ratingStar,
        Reviewer student,
        Instant createdAt,
        Instant updatedAt,
        String status,
        String reason) {

    private static final String NO_REASON = "";

    public record Reviewer(Long id, String firstName, String lastName, String photo, String role) {}

    public static PublicReviewVM fromModel(Review review) {
        ReviewVM reviewVM = ReviewVM.fromModel(review);
        Student student = review.getStudent();
        return new PublicReviewVM(
                reviewVM.id(),
                reviewVM.content(),
                reviewVM.ratingStar(),
                new Reviewer(
                        student.getId(),
                        student.getFirstName(),
                        student.getLastName(),
                        student.getPhoto(),
                        ERole.ROLE_STUDENT.name()),
                reviewVM.created_at(),
                reviewVM.updated_at(),
                reviewVM.status(),
                NO_REASON);
    }
}
