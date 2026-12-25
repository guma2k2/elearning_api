package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.service.StudentAnswerService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentAnswerServiceImpl implements StudentAnswerService {

    private final StudentAnswerRepo studentAnswerRepo;

    private final StudentService studentService;
    private final QuestionLectureRepo questionLectureRepo;

    public StudentAnswerServiceImpl(
            StudentAnswerRepo studentAnswerRepo,
            StudentService studentService,
            QuestionLectureRepo questionLectureRepo) {
        this.studentAnswerRepo = studentAnswerRepo;
        this.studentService = studentService;
        this.questionLectureRepo = questionLectureRepo;
    }

    @Override
    public AnswerLecture create(StudentAnswerPostVM studentAnswerPostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        QuestionLecture questionLecture = questionLectureRepo
                .findById(studentAnswerPostVM.questionLectureId())
                .orElseThrow();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        StudentAnswer studentAnswer = StudentAnswer.builder()
                .content(studentAnswerPostVM.content())
                .student(student)
                .questionLecture(questionLecture)
                .build();

        StudentAnswer savedStudentAnswer = studentAnswerRepo.saveAndFlush(studentAnswer);
        return AnswerLecture.fromModelStudent(savedStudentAnswer);
    }

    @Override
    @Transactional
    public AnswerLecture update(StudentAnswerPostVM studentAnswerPostVM, Long studentAnswerId) {
        StudentAnswer studentAnswer =
                studentAnswerRepo.findById(studentAnswerId).orElseThrow();
        SecurityUtils.requireCurrentUser(studentAnswer.getStudent().getEmail());
        studentAnswer.setContent(studentAnswerPostVM.content());
        StudentAnswer savedStudentAnswer = studentAnswerRepo.saveAndFlush(studentAnswer);
        return AnswerLecture.fromModelStudent(savedStudentAnswer);
    }

    @Override
    @Transactional
    public void delete(Long answerLectureId) {
        studentAnswerRepo.findById(answerLectureId).ifPresent(studentAnswer -> {
            if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
                SecurityUtils.requireCurrentUser(studentAnswer.getStudent().getEmail());
            }
            studentAnswerRepo.delete(studentAnswer);
        });
    }
}
