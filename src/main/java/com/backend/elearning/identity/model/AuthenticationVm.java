package com.backend.elearning.identity.model;

import com.backend.elearning.identity.model.UserVm;

public record AuthenticationVm  (
        String token,
        UserVm user
) {
}
