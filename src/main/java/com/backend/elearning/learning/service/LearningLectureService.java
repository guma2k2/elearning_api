package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningConstant;
import com.backend.elearning.learning.internal.LearningLectureRepository;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import com.backend.elearning.learning.model.LectureProgressVM;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningLectureService {
    LearningLectureRepository learningLectureRepository;
    LectureService lectureService;
    StudentService studentService;
    EnrollmentLookup enrollmentLookup;
    VietnamClock clock;

    @Transactional
    public LectureProgressVM save(LearningLecturePostVM request) {
        Long lectureId = request.lectureId();
        Lecture lecture = lectureService
                .findEntityById(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
        enrollmentLookup.requireEnrolled(lecture.getSection().getCourse().getId());
        String email = SecurityUtils.currentUserEmail();
        Student student = studentService
                .findEntityByEmail(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));

        boolean firstSave = learningLectureRepository.insertIfAbsent(student.getId(), lectureId, clock.now()) == 1;
        LearningLecture progress = learningLectureRepository
                .findForUpdate(student.getId(), lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
        // Read after the row is locked, so that the time since the save of another request is right.
        LocalDateTime now = clock.now();
        int position = lecture.hasTimedVideo()
                ? Math.min(request.watchingSecond(), lecture.getDuration())
                : request.watchingSecond();
        if (!firstSave) {
            progress.setWatchedSecond(progress.getWatchedSecond() + newlyWatched(progress, position, now));
        }
        progress.setWatchingSecond(position);
        progress.setAccessTime(now);
        progress.setFinished(progress.isFinished() || isFinished(lecture, progress, request));
        return LectureProgressVM.fromModel(progress);
    }

    private static int newlyWatched(LearningLecture progress, int position, LocalDateTime now) {
        long moved = position - progress.getWatchingSecond();
        long playable = Duration.between(progress.getAccessTime(), now)
                .multipliedBy(LearningConstant.Video.MAX_PLAYBACK_SPEED)
                .toSeconds();
        return Math.clamp(Math.min(moved, playable), 0, LearningConstant.Video.MAX_SECONDS_PER_SAVE);
    }

    private static boolean isFinished(Lecture lecture, LearningLecture progress, LearningLecturePostVM request) {
        if (!lecture.hasTimedVideo()) {
            return request.finished();
        }
        return progress.getWatchedSecond() * 100L
                >= (long) lecture.getDuration() * LearningConstant.Video.FINISHED_PERCENT;
    }
}
