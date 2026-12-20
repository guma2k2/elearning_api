package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.ExerciseFile;
import com.backend.elearning.classroom.model.ExerciseFilePostVM;
import com.backend.elearning.classroom.model.ExerciseFileRepo;
import com.backend.elearning.classroom.model.ExerciseFileVM;
import com.backend.elearning.classroom.service.ExerciseFileService;

import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.classroom.internal.ExerciseRepository;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.common.util.DateTimeUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ExerciseFileServiceImpl implements ExerciseFileService {

    private final ExerciseFileRepo exerciseFileRepo;

    private final ExerciseRepository exerciseRepository;

   private final StudentService studentService;

    public ExerciseFileServiceImpl(ExerciseFileRepo exerciseFileRepo, ExerciseRepository exerciseRepository, StudentService studentService) {
        this.exerciseFileRepo = exerciseFileRepo;
        this.exerciseRepository = exerciseRepository;
        this.studentService = studentService;
    }


    @Override
    public ExerciseFileVM create(ExerciseFilePostVM exerciseFilePostVM) {
        Exercise exercise = exerciseRepository.findById(exerciseFilePostVM.exerciseId()).orElseThrow();
        ExerciseFile exerciseFile = ExerciseFile.builder()
                .fileName(exerciseFilePostVM.fileName())
                .fileUrl(exerciseFilePostVM.fileUrl())
                .exercise(exercise)
                .build();
        ExerciseFile savedExerciseFile = exerciseFileRepo.saveAndFlush(exerciseFile);
        return ExerciseFileVM.fromModel(savedExerciseFile);
    }

    @Override
    public ExerciseFileVM update(ExerciseFilePostVM exerciseFilePostVM, Long id) {
        ExerciseFile exerciseFile = exerciseFileRepo.findById(id).orElseThrow();
        exerciseFile.setFileName(exerciseFilePostVM.fileName());
        exerciseFile.setFileUrl(exerciseFilePostVM.fileUrl());
        ExerciseFile savedExerciseFile = exerciseFileRepo.saveAndFlush(exerciseFile);
        return ExerciseFileVM.fromModel(savedExerciseFile);
    }

    @Override
    public List<ExerciseFileVM> getByExerciseId(Long exerciseId) {
        List<ExerciseFile> exerciseFiles = exerciseFileRepo.findByExercise(exerciseId);
        return exerciseFiles.stream().map(exerciseFile -> ExerciseFileVM.fromModel(exerciseFile)).toList();
    }

    @Override
    public void delete(Long referenceFileId) {
        exerciseFileRepo.deleteById(referenceFileId);
    }
}
