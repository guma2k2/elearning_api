package com.backend.elearning.common.websocket;

import java.security.Principal;
import org.springframework.security.core.Authentication;

/** The account of a connection. Its name decides who receives a message, so it must not be the email. */
record SocketAccount(String name, Authentication authentication) implements Principal {

    @Override
    public String getName() {
        return name;
    }
}
