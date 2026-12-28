package com.backend.elearning.identity.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.jspecify.annotations.Nullable;

/** A staff user with the settings that only admins may see. The profile of {@code GET /users/{id}} does not have them. */
public record StaffUserVM(
        @JsonUnwrapped UserGetDetailVm user, @Nullable String timezone, String language) {}
