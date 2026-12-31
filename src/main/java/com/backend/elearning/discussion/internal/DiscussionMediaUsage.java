package com.backend.elearning.discussion.internal;

import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.media.service.MediaUsage;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DiscussionMediaUsage implements MediaUsage {

    QuestionLectureRepo questionLectureRepo;
    StudentAnswerRepo studentAnswerRepo;
    UserAnswerRepo userAnswerRepo;

    @Override
    public Set<UUID> findUsedIds() {
        Set<UUID> ids = new HashSet<>();
        ids.addAll(questionLectureRepo.findMediaIds(ID_PATTERN));
        ids.addAll(studentAnswerRepo.findMediaIds(ID_PATTERN));
        ids.addAll(userAnswerRepo.findMediaIds(ID_PATTERN));
        return ids;
    }
}
