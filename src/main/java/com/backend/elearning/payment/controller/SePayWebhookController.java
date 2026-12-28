package com.backend.elearning.payment.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.exception.ValidationErrors;
import com.backend.elearning.payment.internal.SePayConfig;
import com.backend.elearning.payment.model.SePayTransferVM;
import com.backend.elearning.payment.model.SePayWebhookResponse;
import com.backend.elearning.payment.service.PaymentTransactionService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Receives bank transfers from SePay, which repeats a request unless the HTTP status is 2xx. */
@Slf4j
@RestController
@RequestMapping(Constants.AUTH.SEPAY_WEBHOOK_PATH)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SePayWebhookController {

    PaymentTransactionService transactionService;
    SePayConfig sePayConfig;

    /** Runs before the body is read. */
    @ModelAttribute
    public void requireApiKey(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (!sePayConfig.isAuthorized(authorization)) {
            throw new ApplicationException(ErrorCode.UNAUTHENTICATED);
        }
    }

    @PostMapping
    public ResponseEntity<SePayWebhookResponse> receiveTransfer(@Valid @RequestBody SePayTransferVM transfer) {
        transactionService.saveTransfer(transfer);
        return ResponseEntity.ok(new SePayWebhookResponse(true));
    }

    // These replace the GlobalExceptionHandler, whose HTTP 200 would tell SePay not to repeat the transfer.

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        HttpMediaTypeNotSupportedException.class,
        MethodArgumentNotValidException.class
    })
    public ResponseEntity<SePayWebhookResponse> handleInvalidBody(Exception exception) {
        String reason = exception instanceof MethodArgumentNotValidException invalid
                ? ValidationErrors.describe(invalid)
                : exception.getMessage();
        log.warn("Refused an invalid webhook from SePay: {}", reason);
        return refuse(HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler
    public ResponseEntity<SePayWebhookResponse> handleFailure(Exception exception) {
        if (exception instanceof ApplicationException applicationException
                && applicationException.getErrorCode() == ErrorCode.UNAUTHENTICATED) {
            log.warn("Refused a webhook without the right API key");
            return refuse(HttpStatus.UNAUTHORIZED);
        }
        log.error("Could not save a transfer from SePay", exception);
        return refuse(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private static ResponseEntity<SePayWebhookResponse> refuse(HttpStatus status) {
        return ResponseEntity.status(status).body(new SePayWebhookResponse(false));
    }
}
