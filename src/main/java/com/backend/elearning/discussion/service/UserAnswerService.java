package com.backend.elearning.discussion.service;

import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.UserAnswerPostVM;

public interface UserAnswerService {

    AnswerLecture create(UserAnswerPostVM userAnswerPostVM);

    AnswerLecture update(UserAnswerPostVM userAnswerPostVM, Long answerLectureId);

    void delete(Long answerLectureId);
}
