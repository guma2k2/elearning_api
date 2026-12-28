package com.backend.elearning.discussion.service;

import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;

public interface StudentAnswerService {
    AnswerLecture create(StudentAnswerPostVM studentAnswerPostVM);

    AnswerLecture update(AnswerPutVM answerPutVM, Long studentAnswerId);

    void delete(Long answerLectureId);
}
