package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.Lecture;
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
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(
        name = "learning_lecture",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_learning_lecture_student_lecture",
                        columnNames = {"student_id", "lecture_id"}))
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class LearningLecture {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id")
    private Lecture lecture;

    private LocalDateTime accessTime;

    @Builder.Default
    private int watchingSecond = 0;

    /** The watched seconds that count towards finishing a video. */
    @Builder.Default
    @Column(nullable = false)
    @ColumnDefault("0")
    private int watchedSecond = 0;

    private boolean finished;
}
