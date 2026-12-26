package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DiscussionUseCheck implements ContentUseCheck {

    QuestionLectureRepo questionLectureRepo;

    @Override
    public void requireLectureUnused(Long lectureId) {
        if (questionLectureRepo.existsByLectureId(lectureId)) {
            throw new ApplicationException(ErrorCode.LECTURE_IN_USE, lectureId);
        }
    }
}
