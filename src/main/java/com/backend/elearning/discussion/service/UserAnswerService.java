package com.backend.elearning.discussion.service;

import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.UserAnswerPostVM;

public interface UserAnswerService {

    AnswerLecture create(UserAnswerPostVM userAnswerPostVM);

    AnswerLecture update(AnswerPutVM answerPutVM, Long answerLectureId);

    void delete(Long answerLectureId);
}
