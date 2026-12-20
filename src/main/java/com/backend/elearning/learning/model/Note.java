package com.backend.elearning.learning.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "note")
@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
@Builder
public class Note extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id")
    private Lecture lecture ;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @Column(length = 500)
    private String content;

    private int time;
}
