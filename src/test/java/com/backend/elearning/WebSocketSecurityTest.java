package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.LoginSession;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

/** Talks to the real server in raw STOMP frames, because a STOMP client cannot send the forbidden ones (spec 015). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "websocket.session-check-interval=1s")
class WebSocketSecurityTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";
    private static final String WEB_SOCKET = "/ws";
    private static final String SOCK_JS = "/sockjs/ws";
    private static final String NOTIFICATIONS = "/user/queue/notifications";
    private static final String READY = "ready";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @LocalServerPort
    private int port;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    private final List<Client> clients = new ArrayList<>();
    private Long question;

    @BeforeEach
    void prepareAccountsAndQuestion() {
        String domain = "@example.com";
        transaction.executeWithoutResult(_ -> {
            for (String email : List.of(enrolledStudent, otherStudent)) {
                Student student = findStudent(email);
                student.setPassword(passwordEncoder.encode(PASSWORD));
                student.setEmail(email + domain);
            }
            for (String email : List.of(owner, otherInstructor)) {
                User user = findStaff(email);
                user.setPassword(passwordEncoder.encode(PASSWORD));
                user.setGender(EGender.FEMALE);
                user.setDateOfBirth(LocalDate.EPOCH);
                user.setEmail(email + domain);
            }
        });
        enrolledStudent += domain;
        otherStudent += domain;
        owner += domain;
        otherInstructor += domain;
        question = transaction.execute(_ -> {
            QuestionLecture saved = QuestionLecture.builder()
                    .title("Before")
                    .student(findStudent(enrolledStudent))
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .build();
            entityManager.persist(saved);
            return saved.getId();
        });
    }

    @AfterEach
    void disconnect() throws Exception {
        for (Client client : clients) {
            client.session.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {WEB_SOCKET, SOCK_JS})
    void connectingNeedsAWorkingToken(String endpoint) throws Exception {
        String ended = logIn(enrolledStudent);
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + ended));
        String active = logIn(enrolledStudent);
        String expired = jwtUtil.issueToken(
                findStudent(enrolledStudent),
                jwtUtil.getSessionId(active),
                Instant.now().minusSeconds(60));
        String deactivated = logIn(otherStudent);
        transaction.executeWithoutResult(_ -> findStudent(otherStudent).setActive(false));

        open(endpoint).connect(null).expectError("unauthenticated");
        for (String token : List.of("wrong", expired, ended, deactivated)) {
            open(endpoint).connect(token).expectError("invalid_token");
        }
        connected(endpoint, active);
    }

    @ParameterizedTest
    @ValueSource(strings = {WEB_SOCKET, SOCK_JS})
    void peopleWithAccessToTheCourseCanListen(String endpoint) throws Exception {
        makeAdmin(otherInstructor);

        for (String email : List.of(enrolledStudent, owner, otherInstructor)) {
            listen(endpoint, logIn(email));
        }
    }

    @Test
    void othersCannotListenToAQuestion() throws Exception {
        String topic = topic(question);

        connected(WEB_SOCKET, logIn(otherStudent)).subscribe(topic).expectError("course_not_enrolled");
        connected(WEB_SOCKET, logIn(otherInstructor)).subscribe(topic).expectError("unauthorized");
        connected(WEB_SOCKET, logIn(enrolledStudent))
                .subscribe(topic(UNKNOWN_ID))
                .expectError("question_lecture_not_found");
    }

    /** The token names the email, which belongs to the staff account first. */
    @Test
    void aStudentWithTheEmailOfTheOwnerIsRefused() throws Exception {
        String token = transaction.execute(_ -> {
            Student student = Student.builder()
                    .email(owner)
                    .password("")
                    .active(true)
                    .emailVerified(true)
                    .build();
            entityManager.persist(student);
            Instant expiresAt = Instant.now().plusSeconds(600);
            LoginSession session = LoginSession.builder()
                    .student(student)
                    .ipAddress("127.0.0.1")
                    .lastSeenAt(Instant.now())
                    .expiresAt(expiresAt)
                    .build();
            entityManager.persist(session);
            return jwtUtil.issueToken(student, session.getId(), expiresAt);
        });

        open(WEB_SOCKET).connect(token).expectError("invalid_token");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/topic/questions/*",
                "/topic/**",
                "/topic/questions/{id}",
                "/topic/questions/1/more",
                "/topic/questions/99999999999999999999",
                "/topic/other",
                "/queue/notifications",
                "/user/someone/queue/notifications",
                "/user/queue/other",
                "/app/chat/1"
            })
    void otherChannelsAreRefused(String destination) throws Exception {
        makeAdmin(otherInstructor);

        connected(WEB_SOCKET, logIn(otherInstructor)).subscribe(destination).expectError("unauthorized");
    }

    @Test
    void listeningNeedsALoginOnTheSameConnection() throws Exception {
        open(WEB_SOCKET).subscribe(topic(question)).expectError("unauthenticated");
        open(WEB_SOCKET).subscribe(NOTIFICATIONS).expectError("unauthenticated");
        // Both frames arrive in one packet, and the second one is still handled after the first one failed.
        Client client = open(WEB_SOCKET);
        client.send(connectFrame("wrong") + subscribeFrame(topic(question)));
        client.expectError("invalid_token");
        messagingTemplate.convertAndSend(topic(question), "leaked");
        client.expectNothingWith("leaked");
    }

    @Test
    void aConnectionCannotChangeItsAccount() throws Exception {
        String second = logIn(otherInstructor);

        listen(WEB_SOCKET, logIn(owner)).connect(second).expectError("unauthorized");
    }

    @Test
    void clientsCannotSend() throws Exception {
        String token = logIn(enrolledStudent);
        Client listener = listen(WEB_SOCKET, logIn(owner));

        for (String command : List.of("SEND", "MESSAGE")) {
            for (String destination : List.of("/app/chat/" + question, topic(question), "/user/queue/notifications")) {
                Client sender = connected(WEB_SOCKET, token);
                sender.send(command + "\ndestination:" + destination
                        + "\nmessage-id:1\nsubscription:1\ncontent-type:application/json\n\n{\"content\":\"fake\"}\0");
                sender.expectError("unauthorized");
            }
        }
        listener.expectNothingWith("fake");
    }

    @Test
    void theServerSendsNewAnswersWithoutTheEmail() throws Exception {
        Client listener = listen(WEB_SOCKET, logIn(enrolledStudent));

        answer("/api/v1/student-answer", logIn(enrolledStudent), "From a student")
                .andExpect(jsonPath("$.data.user.email").value(enrolledStudent));
        answer("/api/v1/user-answer", logIn(owner), "From the owner")
                .andExpect(jsonPath("$.data.user.email").value(owner));

        String fromStudent = listener.expectFrameWith("From a student");
        String fromOwner = listener.expectFrameWith("From the owner");
        assertThat(listener.answers()).hasSize(2);
        for (String frame : List.of(fromStudent, fromOwner)) {
            assertThat(frame).doesNotContain("email", "@example.com");
        }
        String body = fromOwner.substring(fromOwner.indexOf("\n\n") + 2, fromOwner.indexOf('\0'));
        assertThat(JsonPath.<Integer>read(body, "$.id")).isPositive();
        assertThat(JsonPath.<String>read(body, "$.created_at")).isNotBlank();
        assertThat(JsonPath.<String>read(body, "$.updated_at")).isNotBlank();
        assertThat(JsonPath.<String>read(body, "$.user.first_name")).isEqualTo("In");
        assertThat(JsonPath.<String>read(body, "$.user.last_name")).isEqualTo("Structor");
        assertThat(JsonPath.<String>read(body, "$.user.role")).isEqualTo("ROLE_INSTRUCTOR");
    }

    @Test
    void onlyASavedNewAnswerIsSent() throws Exception {
        String token = logIn(enrolledStudent);
        Client listener = listen(WEB_SOCKET, logIn(owner));

        answer("/api/v1/student-answer", token, "x".repeat(300))
                .andExpect(jsonPath("$.data").value("internal_error"));
        Integer id = JsonPath.read(
                answer("/api/v1/student-answer", token, "Saved")
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.data.id");
        listener.expectFrameWith("Saved");
        mockMvc.perform(put("/api/v1/student-answer/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerBody("Edited")))
                .andExpect(jsonPath("$.data.content").value("Edited"));

        listener.expectNothingWith("Edited");
        assertThat(listener.answers()).hasSize(1);
    }

    @Test
    void notificationsReachOnlyTheirOwnAccount() throws Exception {
        Client student = connected(WEB_SOCKET, logIn(enrolledStudent)).subscribe(NOTIFICATIONS);
        Client instructor = connected(WEB_SOCKET, logIn(owner)).subscribe(NOTIFICATIONS);
        Long studentId = findStudent(enrolledStudent).getId();
        Long ownerId = findStaff(owner).getId();
        await().atMost(TIMEOUT).until(() -> {
            sendTo("student:" + studentId, "for the student");
            sendTo("staff:" + ownerId, "for the owner");
            return student.has("for the student") && instructor.has("for the owner");
        });

        // The same number, but the other kind of account.
        sendTo("staff:" + studentId, "not for the student");
        sendTo("student:" + ownerId, "not for the owner");

        student.expectNothingWith("not for the student");
        instructor.expectNothingWith("not for the owner");
    }

    @Test
    void loggingOutClosesOnlyTheConnectionsOfThatSession() throws Exception {
        String endedToken = logIn(enrolledStudent);
        Client ended = listen(WEB_SOCKET, endedToken);
        Client endedSockJs = listen(SOCK_JS, endedToken);
        Client kept = listen(WEB_SOCKET, logIn(enrolledStudent));

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + endedToken));

        ended.expectClosed();
        endedSockJs.expectClosed();
        answer("/api/v1/user-answer", logIn(owner), "Still here");
        kept.expectFrameWith("Still here");
        assertThat(kept.session.isOpen()).isTrue();
    }

    @Test
    void aRoleChangeClosesTheConnection() throws Exception {
        makeAdmin(otherInstructor);
        Client changed = listen(WEB_SOCKET, logIn(owner));

        mockMvc.perform(put("/api/v1/admin/users/" + findStaff(owner).getId())
                        .header("Authorization", "Bearer " + logIn(otherInstructor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "first_name": "In", "last_name": "Structor", "gender": "FEMALE",
                                 "active": true, "day": 1, "month": 1, "year": 1990, "role": "ROLE_ADMIN"}
                                """.formatted(owner)))
                .andExpect(jsonPath("$.data.role").value("ROLE_ADMIN"));

        changed.expectClosed();
    }

    private Client open(String endpoint) throws Exception {
        WebSocketClient webSocket = new StandardWebSocketClient();
        boolean sockJs = endpoint.equals(SOCK_JS);
        WebSocketClient client = sockJs ? new SockJsClient(List.of(new WebSocketTransport(webSocket))) : webSocket;
        Client opened = new Client();
        opened.session = client.execute(
                        opened,
                        new WebSocketHttpHeaders(),
                        URI.create((sockJs ? "http" : "ws") + "://127.0.0.1:" + port + endpoint))
                .get();
        clients.add(opened);
        return opened;
    }

    /** Waits like every STOMP client, because an error can get lost while the server still sends CONNECTED. */
    private Client connected(String endpoint, String token) throws Exception {
        Client client = open(endpoint).connect(token);
        client.expectFrame("CONNECTED");
        return client;
    }

    /** Returns once messages arrive, because the server does not confirm a subscription. */
    private Client listen(String endpoint, String token) throws Exception {
        Client client = connected(endpoint, token).subscribe(topic(question));
        await().atMost(TIMEOUT).until(() -> {
            messagingTemplate.convertAndSend(topic(question), READY);
            return client.has(READY);
        });
        return client;
    }

    private void sendTo(String account, String message) {
        messagingTemplate.convertAndSendToUser(account, "/queue/notifications", message);
    }

    private ResultActions answer(String path, String token, String content) throws Exception {
        return mockMvc.perform(post(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(answerBody(content)));
    }

    private String answerBody(String content) {
        return """
                {"content": "%s", "question_lecture_id": %d}""".formatted(content, question);
    }

    private String logIn(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)))
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.data.token");
    }

    private void makeAdmin(String email) {
        transaction.executeWithoutResult(_ -> findStaff(email).setRole(ERole.ROLE_ADMIN));
    }

    private User findStaff(String email) {
        return entityManager
                .createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    private static String topic(Long questionId) {
        return "/topic/questions/" + questionId;
    }

    private static String connectFrame(@Nullable String token) {
        String authorization = token == null ? "" : "\nAuthorization:Bearer " + token;
        return "CONNECT\naccept-version:1.2\nhost:localhost\nheart-beat:0,0" + authorization + "\n\n\0";
    }

    private static String subscribeFrame(String destination) {
        return "SUBSCRIBE\nid:" + UUID.randomUUID() + "\ndestination:" + destination + "\n\n\0";
    }

    private static final class Client extends TextWebSocketHandler {

        private final List<String> frames = new CopyOnWriteArrayList<>();
        private WebSocketSession session;

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            frames.add(message.getPayload());
        }

        Client connect(@Nullable String token) throws Exception {
            send(connectFrame(token));
            return this;
        }

        Client subscribe(String destination) throws Exception {
            send(subscribeFrame(destination));
            return this;
        }

        /** The server may have closed the connection already because of an earlier frame. */
        void send(String frame) throws Exception {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(frame));
            }
        }

        boolean has(String text) {
            return frames.stream().anyMatch(frame -> frame.contains(text));
        }

        void expectFrame(String command) {
            await().atMost(TIMEOUT).until(() -> frames.stream().anyMatch(frame -> frame.startsWith(command + "\n")));
        }

        String expectFrameWith(String text) {
            await().atMost(TIMEOUT).until(() -> has(text));
            return frames.stream()
                    .filter(frame -> frame.contains(text))
                    .findFirst()
                    .orElseThrow();
        }

        void expectError(String code) {
            expectFrame("ERROR");
            assertThat(Stream.of(expectFrameWith("ERROR").split("\n"))).contains("message:" + code);
            expectClosed();
        }

        void expectClosed() {
            await().atMost(TIMEOUT).until(() -> !session.isOpen());
        }

        void expectNothingWith(String... texts) {
            await().during(Duration.ofMillis(500))
                    .atMost(TIMEOUT)
                    .until(() -> Stream.of(texts).noneMatch(this::has));
        }

        List<String> answers() {
            return frames.stream()
                    .filter(frame -> frame.startsWith("MESSAGE") && !frame.contains(READY))
                    .toList();
        }
    }
}
