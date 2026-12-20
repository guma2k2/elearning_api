package com.backend.elearning.learning.model;

import com.backend.elearning.common.entity.CustomAuditingEntityListener;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "learning_quiz")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class LearningQuiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    private LocalDateTime accessTime;

    private boolean finished;
}
