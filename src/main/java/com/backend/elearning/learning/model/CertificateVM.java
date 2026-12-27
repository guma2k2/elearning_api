package com.backend.elearning.learning.model;

import java.time.LocalDateTime;

/** Anyone with the code can see this. Never add the email, ids or the reason for revoking. */
public record CertificateVM(
        String code,
        String studentName,
        String courseTitle,
        String instructorName,
        LocalDateTime issuedAt,
        boolean revoked) {
    public static CertificateVM fromModel(Certificate certificate) {
        return new CertificateVM(
                certificate.getCode(),
                certificate.getStudentName(),
                certificate.getCourseTitle(),
                certificate.getInstructorName(),
                certificate.getIssuedAt(),
                certificate.isRevoked());
    }
}
