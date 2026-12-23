package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Lecture;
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

@Service
public class LearningLectureService {

    private final LearningLectureRepository learningLectureRepository;

    private final LectureService lectureService;

    private final StudentService studentService;

    public LearningLectureService(
            LearningLectureRepository learningLectureRepository,
            LectureService lectureService,
            StudentService studentService) {
        this.learningLectureRepository = learningLectureRepository;
        this.lectureService = lectureService;
        this.studentService = studentService;
    }

    public void create(LearningLecturePostVM learningLecturePostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();

        Optional<LearningLecture> learningLectureOptional =
                learningLectureRepository.findByEmailAndLectureId(email, learningLecturePostVM.lectureId());
        if (learningLectureOptional.isPresent()) {
            learningLectureOptional.get().setAccessTime(LocalDateTime.now());
            learningLectureOptional.get().setWatchingSecond(learningLecturePostVM.watchingSecond());
            learningLectureOptional.get().setFinished(learningLecturePostVM.finished());
            learningLectureRepository.save(learningLectureOptional.get());
        } else {
            Lecture lecture = lectureService
                    .findEntityById(learningLecturePostVM.lectureId())
                    .orElseThrow(() ->
                            new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, learningLecturePostVM.lectureId()));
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
