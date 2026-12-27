package com.backend.elearning.common.websocket;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.security.TokenSessions;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

class SocketConnectionsTest {

    private static final int WAIT_MS = 5_000;

    private final TokenSessions tokenSessions = mock();
    private final SocketConnections connections = new SocketConnections(tokenSessions);
    private final WebSocketHandler handler = connections.track(mock());

    @Test
    void closesEveryConnectionOfAnEndedSession_evenIfOneFails() throws Exception {
        UUID ended = UUID.randomUUID();
        UUID active = UUID.randomUUID();
        WebSocketSession failing = open("1", ended);
        WebSocketSession second = open("2", ended);
        WebSocketSession kept = open("3", active);
        doThrow(new IOException("gone")).when(failing).close(any());
        when(tokenSessions.findActive(Set.of(ended, active))).thenReturn(Set.of(active));

        connections.closeEnded();

        verify(failing, timeout(WAIT_MS)).close(CloseStatus.POLICY_VIOLATION);
        verify(second, timeout(WAIT_MS)).close(CloseStatus.POLICY_VIOLATION);
        verify(kept, never()).close(any());
    }

    @Test
    void remembersTheLogin_whenSockJsReportsTheConnectionAgain() throws Exception {
        UUID ended = UUID.randomUUID();
        WebSocketSession socket = open("1", ended);
        handler.afterConnectionEstablished(socket);
        when(tokenSessions.findActive(Set.of(ended))).thenReturn(Set.of());

        connections.closeEnded();

        verify(socket, timeout(WAIT_MS)).close(CloseStatus.POLICY_VIOLATION);
    }

    @Test
    void asksNothing_withoutALoggedInConnection() throws Exception {
        connections.closeEnded();
        WebSocketSession closed = open("1", UUID.randomUUID());
        handler.afterConnectionClosed(closed, CloseStatus.NORMAL);
        handler.afterConnectionEstablished(socket("2"));

        connections.closeEnded();

        verifyNoInteractions(tokenSessions);
    }

    private WebSocketSession open(String id, UUID loginSession) throws Exception {
        WebSocketSession socket = socket(id);
        handler.afterConnectionEstablished(socket);
        connections.logIn(id, loginSession);
        return socket;
    }

    private static WebSocketSession socket(String id) {
        WebSocketSession socket = mock();
        when(socket.getId()).thenReturn(id);
        return socket;
    }
}
