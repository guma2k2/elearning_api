package com.backend.elearning.common.exception;

import lombok.Getter;

/** Its message is English, for the logs. The arguments are kept, so that the response can be in another language. */
@Getter
public class ApplicationException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object[] args;

    public ApplicationException(ErrorCode errorCode) {
        this(errorCode, new Object[0]);
    }

    public ApplicationException(ErrorCode errorCode, Object... args) {
        super(args.length == 0 ? errorCode.getMessage() : errorCode.format(args));
        this.errorCode = errorCode;
        this.args = args;
    }
}
