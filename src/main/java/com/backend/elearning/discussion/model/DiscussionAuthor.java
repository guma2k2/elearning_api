package com.backend.elearning.discussion.model;

import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;

/** Everyone in the course sees this, so it has no email. Students and staff can have the same id: also compare the role. */
public record DiscussionAuthor(Long id, String firstName, String lastName, String photo, String role) {

    public static DiscussionAuthor from(Student student) {
        return new DiscussionAuthor(
                student.getId(),
                student.getFirstName(),
                student.getLastName(),
                student.getPhoto(),
                ERole.ROLE_STUDENT.name());
    }

    public static DiscussionAuthor from(User user) {
        return new DiscussionAuthor(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhoto(),
                user.getRole().name());
    }
}
