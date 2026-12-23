package com.backend.elearning.common.exception;

import com.backend.elearning.common.response.ApiResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Arrays;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tools.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<String>> handleValidation(MethodArgumentNotValidException ex) {
        String errorMessage = ex.getBindingResult().getAllErrors().stream()
                .findFirst()
                .map(this::resolveErrorMessage)
                .orElse(ErrorCode.BAD_REQUEST.getMessage());
        log.error("Validation error: {}", errorMessage);
        return errorResponse(ErrorCode.BAD_REQUEST, errorMessage);
    }

    String resolveErrorMessage(ObjectError error) {
        String message = error.getDefaultMessage();
        if (message == null || message.isBlank()) {
            return (error instanceof FieldError fe ? fe.getField() : "Field") + " is invalid";
        }

        if (error instanceof FieldError fe) {
            String fieldName = fe.getField();
            if (message.contains("{fieldName}")) {
                message = message.replace("{fieldName}", fieldName);
            }
            if (message.contains("${validatedValue")) {
                String nullOrEmpty = (fe.getRejectedValue() == null) ? "null" : "empty";
                message = message.replaceAll("\\$\\{validatedValue[^}]*}", nullOrEmpty);
            }
        }

        return message;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<String>> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .orElse(ErrorCode.BAD_REQUEST.getMessage());
        log.error("Constraint violation: {}", message);
        return errorResponse(ErrorCode.BAD_REQUEST, message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<String>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException ife
                && ife.getTargetType().isEnum()) {
            String field = ife.getPath().isEmpty()
                    ? "unknown"
                    : ife.getPath().getFirst().getPropertyName();
            String rejectedValue = String.valueOf(ife.getValue());
            String allowed = Arrays.stream(ife.getTargetType().getEnumConstants())
                    .map(Object::toString)
                    .collect(Collectors.joining(", "));
            String message = ErrorCode.INVALID_ENUM_VALUE.format(rejectedValue, field, allowed);
            return errorResponse(ErrorCode.INVALID_ENUM_VALUE, message);
        }

        String message = "Invalid request body: " + ex.getMostSpecificCause().getMessage();
        return errorResponse(ErrorCode.BAD_REQUEST, message);
    }

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<ApiResponse<String>> handleException(ApplicationException ex) {
        return errorResponse(ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<String>> handleBadCredentials(BadCredentialsException ex) {
        log.error("Authentication error: {}", ex.getMessage());
        return errorResponse(ErrorCode.AUTH_ERROR, ErrorCode.AUTH_ERROR.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<String>> handleAccessDenied(AccessDeniedException ex) {
        log.error("Access denied: {}", ex.getMessage());
        return errorResponse(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<String>> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        return errorResponse(ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED, ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<String>> handleRuntimeException(Exception ex) {
        log.error("Unhandled exception: ", ex);
        return errorResponse(ErrorCode.UNCATEGORIZED, ErrorCode.UNCATEGORIZED.getMessage());
    }

    private ResponseEntity<ApiResponse<String>> errorResponse(ErrorCode errorCode, String message) {
        // Errors are always JSON, even when the client asked for a file.
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(ApiResponse.error(errorCode, message));
    }
}
