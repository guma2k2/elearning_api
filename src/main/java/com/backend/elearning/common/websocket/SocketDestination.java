package com.backend.elearning.common.websocket;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** The only channels that clients can listen to. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SocketDestination {

    /** Followed by the id of the question. */
    public static final String QUESTION = "/topic/questions/";

    public static final String OWN_NOTIFICATIONS = "/user/queue/notifications";
}
