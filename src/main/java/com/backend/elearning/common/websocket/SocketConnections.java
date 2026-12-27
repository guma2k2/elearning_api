package com.backend.elearning.common.websocket;

import com.backend.elearning.common.security.TokenSessions;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/** The open WebSocket connections. Closes those whose login session has ended. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SocketConnections {

    private final TokenSessions tokenSessions;
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    /** Makes the handler of all connections report when one opens or closes. */
    public WebSocketHandler track(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession socket) throws Exception {
                // SockJS can report the same connection again, which must not forget its login.
                connections.putIfAbsent(socket.getId(), new Connection(socket, null));
                super.afterConnectionEstablished(socket);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) throws Exception {
                connections.remove(socket.getId());
                super.afterConnectionClosed(socket, status);
            }
        };
    }

    void logIn(String socketId, UUID loginSessionId) {
        connections.computeIfPresent(socketId, (_, open) -> new Connection(open.socket(), loginSessionId));
    }

    @Scheduled(
            fixedDelayString = "${websocket.session-check-interval}",
            initialDelayString = "${websocket.session-check-interval}")
    public void closeEnded() {
        Set<UUID> ended = connections.values().stream()
                .map(Connection::loginSessionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ended.isEmpty()) {
            return;
        }
        ended.removeAll(tokenSessions.findActive(ended));
        connections.values().stream()
                .filter(connection ->
                        connection.loginSessionId() != null && ended.contains(connection.loginSessionId()))
                // Closing waits for the client, which must not hold up the other scheduled jobs.
                .forEach(connection -> Thread.startVirtualThread(() -> close(connection.socket())));
    }

    private static void close(WebSocketSession socket) {
        try {
            socket.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException ex) {
            log.warn("Could not close WebSocket connection {}: {}", socket.getId(), ex.getMessage());
        }
    }

    /** The login session is null until the client has sent its token. */
    private record Connection(
            WebSocketSession socket, @Nullable UUID loginSessionId) {}
}
