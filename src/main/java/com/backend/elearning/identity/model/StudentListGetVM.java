package com.backend.elearning.identity.model;

public record StudentListGetVM(
        Long id,
        String email,
        String firstName,
        String lastName,
        String gender,
        boolean active,
        String photo,
        String dateOfBirth,
        boolean mfaEnabled) {
    public static StudentListGetVM fromModelStudent(Student student) {
        String gender = student.getGender() != null ? student.getGender().name() : "";
        String dateOfBirth =
                student.getDateOfBirth() != null ? student.getDateOfBirth().toString() : "";

        return new StudentListGetVM(
                student.getId(),
                student.getEmail(),
                student.getFirstName(),
                student.getLastName(),
                gender,
                student.isActive(),
                student.getPhoto(),
                dateOfBirth,
                student.isMfaOn());
    }
}
