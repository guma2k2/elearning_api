package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

/** Real logins and connections in raw STOMP frames, because a STOMP client cannot send the forbidden ones (spec 015). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "websocket.session-check-interval=1s")
abstract class WebSocketApiTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";
    protected static final String WEB_SOCKET = "/ws";
    protected static final String SOCK_JS = "/sockjs/ws";
    protected static final String NOTIFICATIONS = "/user/queue/notifications";
    protected static final String READY = "ready";
    protected static final Duration TIMEOUT = Duration.ofSeconds(10);

    @LocalServerPort
    private int port;

    @Autowired
    protected FakeMailSender mails;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    protected JWTUtil jwtUtil;

    @Autowired
    protected SimpMessagingTemplate messagingTemplate;

    private final List<Client> clients = new ArrayList<>();
    protected Long question;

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

    protected Client open(String endpoint) throws Exception {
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
    protected Client connected(String endpoint, String token) throws Exception {
        Client client = open(endpoint).connect(token);
        client.expectFrame("CONNECTED");
        return client;
    }

    /** Returns once messages arrive, because the server does not confirm a subscription. */
    protected Client listen(String endpoint, String token) throws Exception {
        Client client = connected(endpoint, token).subscribe(topic(question));
        await().atMost(TIMEOUT).until(() -> {
            messagingTemplate.convertAndSend(topic(question), READY);
            return client.has(READY);
        });
        return client;
    }

    protected void sendTo(String account, String message) {
        messagingTemplate.convertAndSendToUser(account, "/queue/notifications", message);
    }

    protected ResultActions answer(String path, String token, String content) throws Exception {
        return mockMvc.perform(post(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(answerBody(content)));
    }

    protected String answerBody(String content) {
        return """
                {"content": "%s", "question_lecture_id": %d}""".formatted(content, question);
    }

    protected String logIn(String email) throws Exception {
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

    protected void makeAdmin(String email) {
        transaction.executeWithoutResult(_ -> findStaff(email).setRole(ERole.ROLE_ADMIN));
    }

    protected User findStaff(String email) {
        return entityManager
                .createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    protected static String topic(Long questionId) {
        return "/topic/questions/" + questionId;
    }

    protected static String connectFrame(@Nullable String token) {
        String authorization = token == null ? "" : "\nAuthorization:Bearer " + token;
        return "CONNECT\naccept-version:1.2\nhost:localhost\nheart-beat:0,0" + authorization + "\n\n\0";
    }

    protected static String subscribeFrame(String destination) {
        return "SUBSCRIBE\nid:" + UUID.randomUUID() + "\ndestination:" + destination + "\n\n\0";
    }

    protected static final class Client extends TextWebSocketHandler {

        private final List<String> frames = new CopyOnWriteArrayList<>();
        WebSocketSession session;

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
