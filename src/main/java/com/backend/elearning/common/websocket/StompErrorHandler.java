package com.backend.elearning.common.websocket;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

/** Tells the client only the error code. Spring then closes the connection. */
@Slf4j
@Component
public class StompErrorHandler extends StompSubProtocolErrorHandler {

    @Override
    protected Message<byte[]> handleInternal(
            StompHeaderAccessor errorHeaders,
            byte[] payload,
            @Nullable Throwable cause,
            @Nullable StompHeaderAccessor clientHeaders) {
        // Without a cause, it is an error of the message broker and not of a client's frame.
        if (cause != null) {
            errorHeaders.setMessage(findErrorCode(cause, clientHeaders).getCode());
        }
        return super.handleInternal(errorHeaders, payload, cause, clientHeaders);
    }

    private static ErrorCode findErrorCode(Throwable error, @Nullable StompHeaderAccessor clientHeaders) {
        // The channel wraps what the interceptor throws.
        if (error.getCause() instanceof ApplicationException refused) {
            return refused.getErrorCode();
        }
        // Spring itself refuses to log in twice on one connection, and every other command before the login.
        if (error instanceof IllegalStateException && clientHeaders != null) {
            return clientHeaders.getMessageType() == SimpMessageType.CONNECT
                    ? ErrorCode.UNAUTHORIZED
                    : ErrorCode.UNAUTHENTICATED;
        }
        log.error("Could not handle a WebSocket message: ", error);
        return ErrorCode.UNCATEGORIZED;
    }
}
