package com.backend.elearning.course.model;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Data
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class QuizVM extends Curriculum {

    private String description;

    private List<QuestionVM> questions = new ArrayList<>();

    private boolean finished;

    public QuizVM(List<QuestionVM> questions) {
        this.questions = questions;
    }

    public QuizVM(Quiz quiz) {
        super(quiz.getId(), quiz.getTitle(), quiz.getNumber(), ECurriculumType.quiz, quiz.getUpdatedAt());
        this.description = quiz.getDescription();
        this.questions = new ArrayList<>();
    }

    public QuizVM(Quiz quiz, boolean finished) {
        super(quiz.getId(), quiz.getTitle(), quiz.getNumber(), ECurriculumType.quiz, quiz.getUpdatedAt());
        this.description = quiz.getDescription();
        this.questions = new ArrayList<>();
        this.finished = finished;
    }
}
