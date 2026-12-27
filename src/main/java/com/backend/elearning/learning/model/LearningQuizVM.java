package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.QuizVM;
import java.util.List;
import lombok.Getter;

/** A quiz as a student sees it on the learning screen. */
@Getter
public class LearningQuizVM extends Curriculum {
    private final String description;
    private final List<LearningQuestionVM> questions;
    private final boolean finished;

    /** From 0 to 100, or null without an attempt. */
    private final Integer bestScore;

    public LearningQuizVM(QuizVM quiz, boolean finished, Integer bestScore) {
        super(quiz.getId(), quiz.getTitle(), quiz.getNumber(), quiz.getType(), quiz.getUpdatedAt());
        this.description = quiz.getDescription();
        this.questions = quiz.getQuestions().stream()
                .map(question -> LearningQuestionVM.of(question, finished))
                .toList();
        this.finished = finished;
        this.bestScore = bestScore;
    }
}
