package com.backend.elearning.course.model;

import lombok.Getter;

/** What anyone may see of a quiz. Never add the questions or answers here. */
@Getter
public class QuizOutlineVM extends Curriculum {

    private final String description;

    public QuizOutlineVM(Quiz quiz) {
        super(quiz.getId(), quiz.getTitle(), quiz.getNumber(), ECurriculumType.quiz, quiz.getUpdatedAt());
        this.description = quiz.getDescription();
    }
}
