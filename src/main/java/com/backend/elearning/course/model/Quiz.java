package com.backend.elearning.course.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.common.entity.CustomAuditingEntityListener;
import com.backend.elearning.course.model.Question;
import com.backend.elearning.course.model.Section;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class Quiz extends AbstractAuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private float number;
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private Section section;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Question> questions = new ArrayList<>();

    public Quiz(QuizPostVM quizPostVM, Section section) {
        this.id = quizPostVM.id();
        this.title = quizPostVM.title();
        this.number = quizPostVM.number();
        this.description = quizPostVM.description();
        this.section = section;
    }
}
