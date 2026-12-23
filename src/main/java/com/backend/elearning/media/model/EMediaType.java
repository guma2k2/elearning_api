package com.backend.elearning.media.model;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import java.util.Arrays;

public enum EMediaType {
    IMAGE,
    VIDEO,
    FILE;

    public static EMediaType from(String value) {
        return Arrays.stream(values())
                .filter(type -> type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new ApplicationException(ErrorCode.MEDIA_TYPE_NOT_ALLOWED, value));
    }
}
