package com.backend.elearning.classroom.model;

import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserGetVM;

public record ClassroomVM (
        Long id,
        String name,
        String description,
        String image,
        UserGetVM user
) {
    public static ClassroomVM fromModel(Classroom classroom) {
        UserGetVM userGetVM = UserGetVM.fromModel(classroom.getCourse().getUser());
        return new ClassroomVM(classroom.getId(), classroom.getName(), classroom.getDescription(), classroom.getImage(), userGetVM);
    }
}
