package com.backend.elearning.common.exception;

import lombok.Getter;

@Getter
public class ApplicationException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApplicationException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public ApplicationException(ErrorCode errorCode, Object... args) {
        super(args.length == 0 ? errorCode.getMessage() : errorCode.format(args));
        this.errorCode = errorCode;
    }
}
