package com.backend.elearning.classroom.model;

import com.backend.elearning.identity.model.UserGetVM;
import com.backend.elearning.common.util.DateTimeUtils;

public record StudentExerciseGetVM(
        Long id,
        String fileName,
        String fileUrl,
        Boolean submitted,
        String submittedTime,
        UserGetVM student
) {
    public static StudentExerciseGetVM fromModel(StudentExercise studentExercise) {
        String submittedTime = studentExercise.getSubmittedTime() != null ?
                DateTimeUtils.convertLocalDateTimeToString(studentExercise.getSubmittedTime()) : "";
        UserGetVM student = UserGetVM.fromModelStudent(studentExercise.getStudent());
        return new StudentExerciseGetVM(studentExercise.getId(), studentExercise.getFileName(), studentExercise.getFileUrl(),
                studentExercise.getSubmitted(), submittedTime, student);
    }
}
