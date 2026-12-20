package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.classroom.model.ExerciseDetailVM;
import com.backend.elearning.classroom.model.ExercisePostVM;
import com.backend.elearning.classroom.model.ExerciseVM;
import com.backend.elearning.classroom.service.ExerciseService;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.internal.ClassroomRepository;
import com.backend.elearning.classroom.service.ExerciseFileService;
import com.backend.elearning.classroom.model.ExerciseFileVM;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.util.DateTimeUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ExerciseServiceImpl implements ExerciseService {

    private final ExerciseRepository exerciseRepository;

    private final ClassroomRepository classroomRepository;

    private final ExerciseFileService exerciseFileService;

    public ExerciseServiceImpl(ExerciseRepository exerciseRepository, ClassroomRepository classroomRepository, ExerciseFileService exerciseFileService) {
        this.exerciseRepository = exerciseRepository;
        this.classroomRepository = classroomRepository;
        this.exerciseFileService = exerciseFileService;
    }

    @Override
    public ExerciseVM create(ExercisePostVM exercisePostVM) {
        Classroom classroom = classroomRepository.findById(exercisePostVM.classroomId()).orElseThrow();
        LocalDateTime deadline = DateTimeUtils.convertStringToLocalDateTime(exercisePostVM.deadline(), DateTimeUtils.NORMAL_TYPE);

        Exercise exercise = Exercise.builder()
                .title(exercisePostVM.title())
                .submission_deadline(deadline)
                .description(exercisePostVM.description())
                .classroom(classroom)
                .build();

        Exercise savedExercise = exerciseRepository.saveAndFlush(exercise);
        return ExerciseVM.fromModel(savedExercise);
    }

    @Override
    public ExerciseVM update(ExercisePostVM exercisePostVM, Long referenceId) {
        LocalDateTime deadline = DateTimeUtils.convertStringToLocalDateTime(exercisePostVM.deadline(), DateTimeUtils.NORMAL_TYPE);
        Exercise exercise = exerciseRepository.findById(referenceId).orElseThrow();
        exercise.setTitle(exercisePostVM.title());
        exercise.setDescription(exercisePostVM.description());
        exercise.setSubmission_deadline(deadline);
        Exercise savedExercise = exerciseRepository.saveAndFlush(exercise);
        return ExerciseVM.fromModel(savedExercise);
    }

    @Override
    public void delete(Long exerciseId) {
        Exercise exercise = exerciseRepository.findById(exerciseId).orElseThrow();
        if (exercise.getExerciseFiles().size() > 0) {
            throw new ApplicationException(ErrorCode.EXERCISE_HAS_FILES);
        }
        exerciseRepository.deleteById(exerciseId);
    }

    @Override
    public ExerciseDetailVM getById(Long id) {
        Exercise exercise = exerciseRepository.findByIdCustom(id).orElseThrow();
        List<ExerciseFileVM> fileVMS = exerciseFileService.getByExerciseId(id   );
        return ExerciseDetailVM.fromModel(exercise, fileVMS);
    }
}
