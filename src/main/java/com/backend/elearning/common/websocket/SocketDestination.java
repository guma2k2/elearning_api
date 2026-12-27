package com.backend.elearning.common.websocket;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** The channels of the server. Clients can only listen to the first two. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SocketDestination {

    /** Followed by the id of the question. */
    public static final String QUESTION = "/topic/questions/";

    public static final String OWN_NOTIFICATIONS = "/user/queue/notifications";

    /** Where the server sends what an account receives in {@link #OWN_NOTIFICATIONS}. */
    public static final String USER_NOTIFICATIONS = "/queue/notifications";
}
