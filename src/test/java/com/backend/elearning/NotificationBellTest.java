package com.backend.elearning;

import static com.backend.elearning.NotificationClient.NOTIFICATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The four APIs of the bell (spec 015, rules 31 to 36). */
class NotificationBellTest extends NotificationApiTest {

    private static final String UNREAD_COUNT = NOTIFICATIONS + "/unread-count";
    private static final String READ = NOTIFICATIONS + "/{id}/read";
    private static final String READ_ALL = NOTIFICATIONS + "/read";

    private Student account;

    @BeforeEach
    void findAccount() {
        account = findStudent(student);
    }

    @Test
    void theListIsPagedFromNewestToOldest() throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            ids.addFirst(save(account.ref(), true).intValue());
        }
        save(account.ref(), false);

        send(get(NOTIFICATIONS), account)
                .andExpect(jsonPath(
                        "$.data.content[*].id", contains(ids.subList(0, 20).toArray())))
                .andExpect(jsonPath("$.data.page_number").value(0))
                .andExpect(jsonPath("$.data.page_size").value(20))
                .andExpect(jsonPath("$.data.total_pages").value(2))
                .andExpect(jsonPath("$.data.total_elements").value(21))
                .andExpect(jsonPath("$.data.content[0].type").value(COURSE_REVIEWED))
                .andExpect(jsonPath("$.data.content[0].data.course_id").value(12))
                .andExpect(jsonPath("$.data.content[0].data.reason").isEmpty())
                .andExpect(jsonPath("$.data.content[0].read").value(false))
                .andExpect(jsonPath("$.data.content[0].created_at").value("2027-01-15T10:30:00Z"));
        send(get(NOTIFICATIONS).param("pageNum", "1"), account)
                .andExpect(jsonPath("$.data.content[*].id", contains(ids.getLast())));
        send(get(NOTIFICATIONS).param("pageSize", "50"), account)
                .andExpect(jsonPath("$.data.content.length()").value(21));
    }

    @ParameterizedTest
    @CsvSource({"pageSize, 51", "pageSize, 0", "pageNum, -1"})
    void aWrongPageIsRefusedLikeInOtherLists(String parameter, String value) throws Exception {
        String expected = body(mockMvc.perform(
                get("/api/v1/admin/courses/paging").param(parameter, value).with(admin)));

        assertThat(body(send(get(NOTIFICATIONS).param(parameter, value), account)))
                .isEqualTo(expected)
                .contains("\"400\"");
    }

    @Test
    void aReadNotificationLeavesTheUnreadOnes() throws Exception {
        Long first = save(account.ref(), true);
        Long second = save(account.ref(), true);
        save(account.ref(), false);
        expectUnread(2);

        send(put(READ, first), account).andExpect(jsonPath("$.status").value("204"));

        expectUnread(1);
        send(get(NOTIFICATIONS).param("unread", "true"), account)
                .andExpect(jsonPath("$.data.content[*].id", contains(second.intValue())))
                .andExpect(jsonPath("$.data.total_elements").value(1));
        send(get(NOTIFICATIONS), account).andExpect(jsonPath("$.data.content[*].read", contains(false, true)));
    }

    @Test
    void readingAgainKeepsTheFirstTime() throws Exception {
        Long id = save(account.ref(), true);
        send(put(READ, id), account);
        String firstTime = readAt(id);

        send(put(READ, id), account).andExpect(jsonPath("$.status").value("204"));
        send(put(READ_ALL), account).andExpect(jsonPath("$.status").value("204"));

        assertThat(firstTime).isNotNull();
        assertThat(readAt(id)).isEqualTo(firstTime);
    }

    @Test
    void readingAllOnlyAffectsTheAccount() throws Exception {
        save(account.ref(), true);
        save(account.ref(), true);
        Long other = save(findStudent(enrolledStudent).ref(), true);

        send(put(READ_ALL), account).andExpect(jsonPath("$.status").value("204"));

        expectUnread(0);
        assertThat(readAt(other)).isNull();
    }

    @Test
    void notificationsOfOthersDoNotExist() throws Exception {
        Long other = save(findStudent(enrolledStudent).ref(), true);
        Long onlyEmailed = save(account.ref(), false);

        for (Long id : List.of(other, onlyEmailed, UNKNOWN_ID)) {
            expectError(send(put(READ, id), account), "400", ErrorCode.NOTIFICATION_NOT_FOUND);
        }

        assertThat(readAt(other)).isNull();
        assertThat(readAt(onlyEmailed)).isNull();
    }

    @Test
    void aStaffUserWithTheSameIdAndEmailIsAnotherAccount() throws Exception {
        Long notification = save(account.ref(), true);
        User staff = User.builder()
                .id(account.getId())
                .email(account.getEmail())
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build();

        assertThat(bell.list(staff)).isEmpty();
        send(get(UNREAD_COUNT), staff).andExpect(jsonPath("$.data.count").value(0));
        expectError(send(put(READ, notification), staff), "400", ErrorCode.NOTIFICATION_NOT_FOUND);
        send(put(READ_ALL), staff);

        expectUnread(1);
    }

    @Test
    void readingAtTheSameTimeSucceeds() throws Exception {
        Long id = save(account.ref(), true);

        List<String> errors = errorsWhenSentAtOnce(
                () -> send(put(READ, id), account),
                () -> send(put(READ, id), account),
                () -> send(put(READ_ALL), account),
                () -> send(put(READ_ALL), account));

        assertThat(errors).isEqualTo(Collections.nCopies(4, null));
        expectUnread(0);
    }

    @Test
    void everyApiNeedsALogin() throws Exception {
        for (MockHttpServletRequestBuilder request :
                List.of(get(NOTIFICATIONS), get(UNREAD_COUNT), put(READ, 1), put(READ_ALL))) {
            expectError(mockMvc.perform(request.with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
        }
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MfaAccount caller) throws Exception {
        return mockMvc.perform(request.with(user(caller)));
    }

    private void expectUnread(int count) throws Exception {
        send(get(UNREAD_COUNT), account).andExpect(jsonPath("$.data.count").value(count));
    }

    private String readAt(Long id) {
        return jdbcTemplate.queryForObject("select read_at::text from notification where id = ?", String.class, id);
    }

    private Long save(AccountRef recipient, boolean inApp) {
        boolean student = recipient.type() == AccountType.STUDENT;
        return jdbcTemplate.queryForObject(
                """
                        insert into notification (student_id, user_id, type, event_key, data, in_app, created_at)
                        values (?, ?, 'COURSE_REVIEWED', ?,
                                '{"course_id": 12, "course_title": "Spring", "result": "APPROVED", "reason": null}', ?,
                                '2027-01-15 10:30:00.123')
                        returning id""",
                Long.class,
                student ? recipient.id() : null,
                student ? null : recipient.id(),
                UUID.randomUUID().toString(),
                inApp);
    }
}
