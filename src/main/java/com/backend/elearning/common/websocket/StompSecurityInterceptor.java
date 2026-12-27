package com.backend.elearning.common.websocket;

import static com.backend.elearning.common.constant.Constants.AUTH.AUTHORIZATION_HEADER;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenAuthenticator;
import com.backend.elearning.common.security.TokenSessions;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

/** Checks everything that clients send over a WebSocket connection. */
@Component
public class StompSecurityInterceptor implements ChannelInterceptor {

    /** At most 18 digits, so the id always fits into a Long. */
    private static final Pattern QUESTION_CHANNEL =
            Pattern.compile(Pattern.quote(SocketDestination.QUESTION) + "(\\d{1,18})");

    private final TokenAuthenticator tokenAuthenticator;
    private final TokenSessions tokenSessions;
    private final SocketConnections socketConnections;
    private final QuestionChannelAccess questionChannelAccess;

    public StompSecurityInterceptor(
            JWTUtil jwtUtil,
            UserDetailsService userDetailsService,
            TokenSessions tokenSessions,
            SocketConnections socketConnections,
            QuestionChannelAccess questionChannelAccess) {
        this.tokenAuthenticator = new TokenAuthenticator(jwtUtil, userDetailsService, tokenSessions);
        this.tokenSessions = tokenSessions;
        this.socketConnections = socketConnections;
        this.questionChannelAccess = questionChannelAccess;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        // Messages of the server itself, such as heartbeats and the end of a connection, are not STOMP commands.
        if (accessor == null || accessor.getMessageType() == null) {
            return message;
        }
        switch (accessor.getMessageType()) {
            case CONNECT -> connect(accessor);
            case SUBSCRIBE -> requireAccess(accessor);
            // By type, because Spring broadcasts a client's MESSAGE command in the same way as SEND.
            case MESSAGE -> throw new ApplicationException(ErrorCode.UNAUTHORIZED);
            default -> {}
        }
        return message;
    }

    private void connect(StompHeaderAccessor accessor) {
        String token = TokenAuthenticator.bearerToken(accessor.getFirstNativeHeader(AUTHORIZATION_HEADER));
        if (token == null) {
            throw new ApplicationException(ErrorCode.UNAUTHENTICATED);
        }
        Authentication authentication = tokenAuthenticator.authenticate(token);
        socketConnections.logIn(accessor.getSessionId(), (UUID) authentication.getDetails());
        accessor.setUser(new SocketAccount(
                tokenSessions.accountKey((UserDetails) authentication.getPrincipal()), authentication));
    }

    private void requireAccess(StompHeaderAccessor accessor) {
        // Spring still handles the frames that arrived together with a refused CONNECT.
        if (!(accessor.getUser() instanceof SocketAccount account)) {
            throw new ApplicationException(ErrorCode.UNAUTHENTICATED);
        }
        String destination = accessor.getDestination();
        if (SocketDestination.OWN_NOTIFICATIONS.equals(destination)) {
            return;
        }
        Long questionId = findQuestionId(destination);
        new DelegatingSecurityContextRunnable(
                        () -> questionChannelAccess.requireAccess(questionId),
                        new SecurityContextImpl(account.authentication()))
                .run();
    }

    private static Long findQuestionId(@Nullable String destination) {
        Matcher matcher = QUESTION_CHANNEL.matcher(destination == null ? "" : destination);
        if (!matcher.matches()) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        return Long.valueOf(matcher.group(1));
    }
}
