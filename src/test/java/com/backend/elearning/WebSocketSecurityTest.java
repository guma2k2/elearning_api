package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.identity.model.LoginSession;
import com.backend.elearning.identity.model.Student;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** Who can connect, listen and send (spec 015, part A). */
class WebSocketSecurityTest extends WebSocketApiTest {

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
                .andExpect(jsonPath("$.data.user.role").value("ROLE_STUDENT"));
        answer("/api/v1/user-answer", logIn(owner), "From the owner")
                .andExpect(jsonPath("$.data.user.role").value("ROLE_INSTRUCTOR"));

        String fromStudent = listener.expectFrameWith("From a student");
        String fromOwner = listener.expectFrameWith("From the owner");
        assertThat(listener.answers()).hasSize(2);
        for (String frame : List.of(fromStudent, fromOwner)) {
            assertThat(frame).doesNotContain("email", "@example.com").containsPattern("\"created_at\":\"[0-9T:.-]+Z\"");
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

        answer("/api/v1/student-answer", token, "x".repeat(5001))
                .andExpect(jsonPath("$.data").value("bad_request"));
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
}
