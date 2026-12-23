package com.backend.elearning.common.response;

import com.backend.elearning.common.exception.ErrorCode;

public record ApiResponse<T>(String status, String message, T data) {

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("200", "success", data);
    }

    public static <T> ApiResponse<T> successWithNoContent() {
        return new ApiResponse<>("204", "success", null);
    }

    public static ApiResponse<String> error(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.getStatus(), message, errorCode.getCode());
    }
}
