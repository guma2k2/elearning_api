package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Keeps copies of the names, so that later changes to them do not change an issued certificate. */
@Entity
@Table(
        name = "certificate",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_certificate_code", columnNames = "code"),
            @UniqueConstraint(
                    name = "uk_certificate_student_course",
                    columnNames = {"student_id", "course_id"})
        })
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Builder
public class Certificate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 16, nullable = false)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id")
    private Course course;

    @Column(length = 50, nullable = false)
    private String studentName;

    @Column(nullable = false)
    private String courseTitle;

    @Column(nullable = false)
    private String instructorName;

    @Column(nullable = false)
    private LocalDateTime issuedAt;

    private LocalDateTime revokedAt;

    // Without a foreign key, so the admin can still be deleted.
    private Long revokedBy;

    private String revokedReason;

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public void revoke(LocalDateTime at, Long adminId, String reason) {
        revokedAt = at;
        revokedBy = adminId;
        revokedReason = reason;
    }
}
