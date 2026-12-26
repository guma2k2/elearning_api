package com.backend.elearning.identity.model;

/** A staff user in the admin list. Unlike {@link UserVm}, which is also part of a login, it tells whether MFA is on. */
public record UserListGetVM(
        Long id,
        String email,
        String firstName,
        String lastName,
        String gender,
        boolean active,
        String photoURL,
        String dateOfBirth,
        String role,
        boolean mfaEnabled) {
    public static UserListGetVM fromModel(User user) {
        return new UserListGetVM(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getGender().name(),
                user.isActive(),
                user.getPhoto(),
                user.getDateOfBirth().toString(),
                user.getRole().name(),
                user.isMfaOn());
    }
}
