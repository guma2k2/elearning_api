package com.backend.elearning.common.exception;

import com.backend.elearning.common.language.Phrase;
import com.backend.elearning.common.language.Translator;
import com.backend.elearning.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.LocaleResolver;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GlobalExceptionHandler {

    private static final Phrase INVALID_BODY =
            Phrase.of("phrase.request.invalid_body", "The request body is missing or is not valid JSON");

    Translator translator;
    // Asked directly, because errors of the security filters come before Spring MVC has chosen a language.
    LocaleResolver localeResolver;

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<String>> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        log.error("Validation error: {}", ValidationErrors.describe(ex));
        return badRequest(request, ex.getAllErrors());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<String>> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        log.error("Constraint violation: {}", ValidationErrors.describe(ex.getConstraintViolations()));
        return ex.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .map(message -> errorResponse(ErrorCode.BAD_REQUEST, message))
                .orElseGet(() -> translated(request, ErrorCode.BAD_REQUEST));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<String>> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        if (ex.getCause() instanceof InvalidFormatException ife
                && ife.getTargetType().isEnum()) {
            String field = ife.getPath().isEmpty()
                    ? "unknown"
                    : ife.getPath().getFirst().getPropertyName();
            String rejectedValue = String.valueOf(ife.getValue());
            return invalidEnumValue(request, rejectedValue, field, ife.getTargetType());
        }

        log.warn("Request body not readable: {}", ex.getMostSpecificCause().getMessage());
        return badRequest(
                request,
                findWrongField(ex)
                        .map(field -> Phrase.of("phrase.request.invalid_field", "Invalid value for field '%s'", field))
                        .orElse(INVALID_BODY));
    }

    /** Empty when the JSON itself is broken, also inside a field. */
    private static Optional<String> findWrongField(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof JacksonException cause
                && (cause instanceof DatabindException || cause instanceof InputCoercionException)
                && !cause.getPath().isEmpty()) {
            return Optional.of(pathOf(cause.getPath()));
        }
        return Optional.empty();
    }

    /** Such as {@code answers[0].correct}. */
    private static String pathOf(List<JacksonException.Reference> references) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : references) {
            if (reference.getPropertyName() == null) {
                path.append('[').append(reference.getIndex()).append(']');
            } else {
                path.append(path.isEmpty() ? "" : ".").append(reference.getPropertyName());
            }
        }
        return path.toString();
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<String>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        // For a list, the cause describes the element that failed and the exception itself the whole list.
        if (ex.getCause() instanceof ConversionFailedException cause
                && cause.getTargetType().getType().isEnum()) {
            return invalidEnumValue(
                    request,
                    String.valueOf(cause.getValue()),
                    ex.getName(),
                    cause.getTargetType().getType());
        }
        log.warn("Request parameter not readable: {}", ex.getMessage());
        return badRequest(
                request,
                Phrase.of("phrase.request.invalid_parameter", "Invalid value for parameter '%s'", ex.getName()));
    }

    /** Constraints on request parameters, such as the page size. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<String>> handleParameterValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        return badRequest(request, ex.getAllErrors());
    }

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<ApiResponse<String>> handleException(ApplicationException ex, HttpServletRequest request) {
        return translated(request, ex.getErrorCode(), ex.getArgs());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<String>> handleBadCredentials(
            BadCredentialsException ex, HttpServletRequest request) {
        log.error("Authentication error: {}", ex.getMessage());
        return translated(request, ErrorCode.AUTH_ERROR);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<String>> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        log.error("Access denied: {}", ex.getMessage());
        return translated(request, ErrorCode.UNAUTHORIZED);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<String>> handleMaxUploadSizeExceeded(HttpServletRequest request) {
        return translated(request, ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<String>> handleRuntimeException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception: ", ex);
        return translated(request, ErrorCode.UNCATEGORIZED);
    }

    private ResponseEntity<ApiResponse<String>> invalidEnumValue(
            HttpServletRequest request, String value, String field, Class<?> enumType) {
        String allowed =
                Arrays.stream(enumType.getEnumConstants()).map(Object::toString).collect(Collectors.joining(", "));
        return translated(request, ErrorCode.INVALID_ENUM_VALUE, value, field, allowed);
    }

    /** The messages of constraints are already in the language of the request. */
    private ResponseEntity<ApiResponse<String>> badRequest(
            HttpServletRequest request, List<? extends MessageSourceResolvable> errors) {
        return errors.stream()
                .findFirst()
                .map(MessageSourceResolvable::getDefaultMessage)
                .map(message -> errorResponse(ErrorCode.BAD_REQUEST, message))
                .orElseGet(() -> translated(request, ErrorCode.BAD_REQUEST));
    }

    private ResponseEntity<ApiResponse<String>> badRequest(HttpServletRequest request, Phrase message) {
        return errorResponse(
                ErrorCode.BAD_REQUEST, translator.translate(localeResolver.resolveLocale(request), message));
    }

    private ResponseEntity<ApiResponse<String>> translated(
            HttpServletRequest request, ErrorCode errorCode, Object... args) {
        return errorResponse(errorCode, translator.translate(localeResolver.resolveLocale(request), errorCode, args));
    }

    private static ResponseEntity<ApiResponse<String>> errorResponse(ErrorCode errorCode, String message) {
        // Errors are always JSON, even when the client asked for a file.
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(ApiResponse.error(errorCode, message));
    }
}
