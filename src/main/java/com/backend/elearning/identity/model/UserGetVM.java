package com.backend.elearning.identity.model;

public record UserGetVM(Long id, String firstName, String lastName, String email, String photo, String role) {
    public static UserGetVM fromModel(User user) {
        return new UserGetVM(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhoto(),
                user.getRole().name());
    }

    public static UserGetVM fromModelStudent(Student student) {
        return new UserGetVM(
                student.getId(),
                student.getFirstName(),
                student.getLastName(),
                student.getEmail(),
                student.getPhoto(),
                ERole.ROLE_STUDENT.name());
    }
}
