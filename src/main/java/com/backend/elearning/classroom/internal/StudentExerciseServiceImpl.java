package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.StudentExercise;
import com.backend.elearning.classroom.model.StudentExerciseGetVM;
import com.backend.elearning.classroom.model.StudentExercisePostVM;
import com.backend.elearning.classroom.model.StudentExerciseVM;
import com.backend.elearning.classroom.service.StudentExerciseService;

import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.classroom.internal.ExerciseRepository;
import com.backend.elearning.classroom.model.ExerciseVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.common.util.DateTimeUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class StudentExerciseServiceImpl implements StudentExerciseService {

    private final StudentExerciseRepository studentExerciseRepository;

    private final ExerciseRepository exerciseRepository;

    private final StudentService studentService;

    public StudentExerciseServiceImpl(StudentExerciseRepository studentExerciseRepository, ExerciseRepository exerciseRepository, StudentService studentService) {
        this.studentExerciseRepository = studentExerciseRepository;
        this.exerciseRepository = exerciseRepository;
        this.studentService = studentService;
    }


    @Override
    public StudentExerciseVM create(StudentExercisePostVM studentExercisePostVM) {
        Exercise exercise = exerciseRepository.findById(studentExercisePostVM.exerciseId()).orElseThrow();

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();

        StudentExercise studentExercise = StudentExercise.builder()
                .student(student)
                .submitted(studentExercisePostVM.submitted())
                .fileUrl(studentExercisePostVM.fileUrl())
                .fileName(studentExercisePostVM.fileName())
                .exercise(exercise)
                .build();
        if (studentExercisePostVM.submitted()) {
            studentExercise.setSubmittedTime(LocalDateTime.now());
        }

        StudentExercise savedStudentExercise = studentExerciseRepository.saveAndFlush(studentExercise);
        return StudentExerciseVM.fromModel(savedStudentExercise);
    }

    @Override
    public StudentExerciseVM update(StudentExercisePostVM studentExercisePostVM, Long id) {
        StudentExercise studentExercise = studentExerciseRepository.findById(id).orElseThrow();
        studentExercise.setFileName(studentExercisePostVM.fileName());
        studentExercise.setFileUrl(studentExercisePostVM.fileUrl());
        studentExercise.setSubmitted(studentExercisePostVM.submitted());
        if (studentExercisePostVM.submitted()) {
            studentExercise.setSubmittedTime(LocalDateTime.now());
        }
        StudentExercise savedStudentExercise = studentExerciseRepository.saveAndFlush(studentExercise);
        return StudentExerciseVM.fromModel(savedStudentExercise);
    }

    @Override
    public void delete(Long exerciseId) {
        studentExerciseRepository.deleteById(exerciseId);
    }

    @Override
    public StudentExerciseVM getByExerciseId(Long exerciseId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Optional<StudentExercise> studentExerciseOptional = studentExerciseRepository.findByExerciseIdAndStudent(email, exerciseId);
        if (studentExerciseOptional.isPresent()) {
            StudentExercise studentExercise = studentExerciseOptional.get();
            return StudentExerciseVM.fromModel(studentExercise);
        }
        return null;
    }

    @Override
    public List<StudentExerciseGetVM> getListByExerciseId(Long exerciseId) {
        List<StudentExercise> studentExercises = studentExerciseRepository.findByExerciseId(exerciseId);
        List<StudentExerciseGetVM> studentExerciseVMS = studentExercises.stream().map(StudentExerciseGetVM::fromModel).toList();
        return studentExerciseVMS;
    }
}
