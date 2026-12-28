package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.notification.model.NotificationChannels;
import com.backend.elearning.notification.model.NotificationSettings;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** New notifications appear in every open tab of the recipient, and nowhere else (spec 015, rule 22). */
class NotificationRealtimeTest extends WebSocketApiTest {

    private static final long FIRST_FREE_ID = 1_000_000_000L;
    private static final long ANY_ADMIN = 1L;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SettingStore settingStore;

    @AfterEach
    void deleteSettings() {
        jdbcTemplate.update("delete from setting where key = 'NOTIFICATION'");
    }

    @Test
    void everyTabOfTheRecipientAndNobodyElseReceivesIt() throws Exception {
        long sameId = ThreadLocalRandom.current().nextLong(FIRST_FREE_ID, Long.MAX_VALUE);
        jdbcTemplate.update("update student set id = ? where email = ?", sameId, otherStudent);
        jdbcTemplate.update("update \"user\" set id = ? where email = ?", sameId, otherInstructor);
        jdbcTemplate.update("update question_lecture set student_id = ? where id = ?", sameId, question);
        Student asker = findStudent(otherStudent);
        String token = logIn(otherStudent);
        Client firstTab = listenAs(token, asker.ref().key());
        Client secondTab = listenAs(token, asker.ref().key());
        Client staffWithSameIdAndEmail = listenAs(
                logIn(otherInstructor), findStaff(otherInstructor).ref().key());
        jdbcTemplate.update("update \"user\" set email = ? where id = ?", otherStudent, sameId);
        Client owned = listenAs(logIn(owner), findStaff(owner).ref().key());

        answer("/api/v1/user-answer", logIn(owner), "Only for you");

        String pushed = firstTab.expectFrameWith("Only for you");
        assertThat(secondTab.expectFrameWith("Only for you")).contains("NEW_ANSWER");
        Map<String, Object> message =
                JsonPath.read(pushed.substring(pushed.indexOf("\n\n") + 2).replace("\0", ""), "$");
        assertThat((String) message.get("created_at")).endsWith("Z");
        assertThat(new NotificationClient(mockMvc).list(asker)).containsExactly(message);
        staffWithSameIdAndEmail.expectNothingWith("Only for you");
        owned.expectNothingWith("Only for you");
        assertThat(firstTab.answers()).hasSize(1);
    }

    @Test
    void nothingIsPushedWhenRealtimeIsOff() throws Exception {
        NotificationChannels emailOnly = new NotificationChannels(true, false);
        settingStore.save(
                SettingGroup.NOTIFICATION,
                new NotificationSettings(emailOnly, emailOnly, emailOnly, emailOnly, emailOnly),
                ANY_ADMIN);
        Client tab = listenAs(
                logIn(enrolledStudent), findStudent(enrolledStudent).ref().key());

        answer("/api/v1/user-answer", logIn(owner), "Only by email");

        await().atMost(TIMEOUT).until(() -> !mails.to(enrolledStudent).isEmpty());
        tab.expectNothingWith("Only by email");
    }

    private Client listenAs(String token, String account) throws Exception {
        Client client = connected(WEB_SOCKET, token).subscribe(NOTIFICATIONS);
        await().atMost(TIMEOUT).until(() -> {
            sendTo(account, READY);
            return client.has(READY);
        });
        return client;
    }
}
