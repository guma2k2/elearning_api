package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningLectureRepository;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningLectureService {

    private final LearningLectureRepository learningLectureRepository;

    private final LectureService lectureService;

    private final StudentService studentService;

    private final EnrollmentLookup enrollmentLookup;

    public LearningLectureService(
            LearningLectureRepository learningLectureRepository,
            LectureService lectureService,
            StudentService studentService,
            EnrollmentLookup enrollmentLookup) {
        this.learningLectureRepository = learningLectureRepository;
        this.lectureService = lectureService;
        this.studentService = studentService;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Transactional
    public void create(LearningLecturePostVM learningLecturePostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Lecture lecture = lectureService
                .findEntityById(learningLecturePostVM.lectureId())
                .orElseThrow(
                        () -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, learningLecturePostVM.lectureId()));
        enrollmentLookup.requireEnrolled(lecture.getSection().getCourse().getId());

        Optional<LearningLecture> learningLectureOptional =
                learningLectureRepository.findByEmailAndLectureId(email, learningLecturePostVM.lectureId());
        if (learningLectureOptional.isPresent()) {
            learningLectureOptional.get().setAccessTime(LocalDateTime.now());
            learningLectureOptional.get().setWatchingSecond(learningLecturePostVM.watchingSecond());
            learningLectureOptional.get().setFinished(learningLecturePostVM.finished());
            learningLectureRepository.save(learningLectureOptional.get());
        } else {
            Student student = studentService
                    .findEntityByEmail(email)
                    .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));
            LearningLecture learningLecture = LearningLecture.builder()
                    .lecture(lecture)
                    .student(student)
                    .accessTime(LocalDateTime.now())
                    .finished(learningLecturePostVM.finished())
                    .watchingSecond(learningLecturePostVM.watchingSecond())
                    .build();
            learningLectureRepository.save(learningLecture);
        }
    }
}
