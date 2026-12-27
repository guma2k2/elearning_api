package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;

/** The result of one attempt. The chosen answers are not stored. */
@Entity
@Table(
        name = "quiz_attempt",
        indexes = @Index(name = "idx_quiz_attempt_student_quiz", columnList = "student_id, quiz_id"))
@Check(constraints = "question_count > 0")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Builder
public class QuizAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    private int correctCount;

    /** Only the questions that can be graded. */
    private int questionCount;

    private boolean passed;

    @Column(nullable = false)
    private LocalDateTime submittedAt;
}
