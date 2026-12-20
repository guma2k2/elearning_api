package com.backend.elearning.classroom.model;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "review_classroom")
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ReviewClassroom extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String content;

    private int ratingStar;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Builder.Default
    private boolean status = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;
}
