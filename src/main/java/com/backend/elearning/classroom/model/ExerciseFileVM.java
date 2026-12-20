package com.backend.elearning.classroom.model;

public record ExerciseFileVM(
        Long id,
        String fileName,
        String fileUrl

) {

    public static ExerciseFileVM fromModel(ExerciseFile exerciseFile) {

        return new ExerciseFileVM(exerciseFile.getId(), exerciseFile.getFileName(), exerciseFile.getFileUrl()
                );
    }
}
