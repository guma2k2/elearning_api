package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.websocket.QuestionChannelAccess;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class QuestionChannelAccessImpl implements QuestionChannelAccess {

    QuestionLectureRepo questionLectureRepo;
    EnrollmentLookup enrollmentLookup;

    @Override
    @Transactional(readOnly = true)
    public void requireAccess(Long questionId) {
        QuestionLecture question = questionLectureRepo
                .findById(questionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_LECTURE_NOT_FOUND, questionId));
        enrollmentLookup.requireCourseAccess(question.getLecture().getSection().getCourse());
    }
}
