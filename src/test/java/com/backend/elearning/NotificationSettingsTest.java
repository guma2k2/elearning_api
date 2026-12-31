package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.MfaEnabledEvent;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.EmailChangeService;
import com.backend.elearning.notification.model.NotificationChannels;
import com.backend.elearning.notification.model.NotificationSettings;
import com.jayway.jsonpath.JsonPath;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Admins turn the email and realtime of each type on and off (spec 015, part C). */
@Import(RedisTestConfig.class)
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
class NotificationSettingsTest extends NotificationApiTest {

    private static final String SETTINGS = "/api/v1/admin/settings/notifications";
    private static final String ON = "{\"email\": true, \"realtime\": true}";
    private static final List<String> TYPES =
            List.of("purchase_completed", "new_question", "new_answer", "course_reviewed", "payment_action_required");

    @Autowired
    private EmailChangeService emailChangeService;

    @Test
    void everythingIsOnUntilItIsChanged() throws Exception {
        assertThat(settings(view(admin))).isEqualTo(JsonPath.read(settingsJson("", ON), "$"));
        assertThat(savedSettings()).isZero();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"purchase_completed", "new_question", "new_answer", "course_reviewed", "payment_action_required"
            })
    void aChangeIsSavedWithTheAdminWhoMadeIt(String type) throws Exception {
        String json = settingsJson(type, "{\"email\": true, \"realtime\": false}");

        assertThat(settings(change(json, admin))).isEqualTo(JsonPath.read(json, "$"));

        assertThat(settings(view(admin))).isEqualTo(JsonPath.read(json, "$"));
        assertThat(jdbcTemplate.queryForObject("select updated_by from setting where key = 'NOTIFICATION'", Long.class))
                .isEqualTo(adminId);
    }

    @ParameterizedTest
    @CsvSource({"true, true", "true, false", "false, true", "false, false"})
    void theSwitchesDecideWhatIsSent(boolean email, boolean realtime) throws Exception {
        String chosen = "{\"email\": %s, \"realtime\": %s}".formatted(email, realtime);
        change(settingsJson("new_question", chosen), admin);

        ask("Question");
        waitUntilEventsAreHandled();

        assertThat(mails.to(owner)).hasSize(email ? 1 : 0);
        assertThat(staffData(owner, NEW_QUESTION)).hasSize(realtime ? 1 : 0);
        assertThat(savedRows(findStaff(owner).ref())).isEqualTo(email || realtime ? 1 : 0);

        // Neither sends the old one, nor hides what is already in the bell.
        change(settingsJson("", ON), admin);
        assertThat(mails.to(owner)).hasSize(email ? 1 : 0);
        assertThat(staffData(owner, NEW_QUESTION)).hasSize(realtime ? 1 : 0);
        change(settingsJson("new_question", "{\"email\": false, \"realtime\": false}"), admin);
        assertThat(staffData(owner, NEW_QUESTION)).hasSize(realtime ? 1 : 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "{\"email\": true}", "{\"email\": null, \"realtime\": true}"})
    void incompleteSettingsAreRefused(String channels) throws Exception {
        for (String type : TYPES) {
            expectError(change(settingsJson(type, channels), admin), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(savedSettings()).isZero();
    }

    @Test
    void aMissingTypeIsRefused() throws Exception {
        for (String missing : TYPES) {
            String json = TYPES.stream()
                    .filter(type -> !type.equals(missing))
                    .map(type -> "\"%s\": %s".formatted(type, ON))
                    .collect(Collectors.joining(", ", "{", "}"));
            expectError(change(json, admin), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(savedSettings()).isZero();
    }

    @Test
    void onlyAdminsCanViewAndChange() throws Exception {
        for (RequestPostProcessor other : List.of(as(student, "STUDENT"), as(owner, "INSTRUCTOR"))) {
            expectError(view(other), "403", ErrorCode.UNAUTHORIZED);
            expectError(change(settingsJson("", ON), other), "403", ErrorCode.UNAUTHORIZED);
        }
        expectError(view(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(change(settingsJson("", ON), anonymous()), "401", ErrorCode.UNAUTHENTICATED);

        assertThat(savedSettings()).isZero();
    }

    @Test
    void accountEmailsCannotBeTurnedOff() throws Exception {
        NotificationChannels off = new NotificationChannels(false, false);
        saveSettings(new NotificationSettings(off, off, off, off, off));
        Student account = findStudent(student);
        String registered = "new-" + student + "@example.com";
        String changed = "changed-" + student + "@example.com";

        mockMvc.perform(post("/api/v1/auth/register")
                        .header(SignInSites.HEADER, STUDENT_SITE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Secret-123", "first_name": "A", "last_name": "B"}""".formatted(registered)))
                .andExpect(jsonPath("$.status").value("200"));
        emailChangeService.request(student, changed);
        transaction.executeWithoutResult(_ -> {
            eventPublisher.publishEvent(new MfaEnabledEvent(account.ref()));
            eventPublisher.publishEvent(new SocialStudentRegisteredEvent(account.getId(), OauthProvider.GOOGLE));
        });
        waitUntilEventsAreHandled();

        assertThat(mails.to(registered))
                .extracting(FakeMailSender.Mail::subject)
                .containsExactly("Account Verification");
        assertThat(mails.to(changed))
                .extracting(FakeMailSender.Mail::subject)
                .containsExactly("Confirm your email change");
        assertThat(mails.to(student))
                .extracting(FakeMailSender.Mail::subject)
                .containsExactlyInAnyOrder(
                        "Confirm your email change", "Two-step login is turned on", "Your new account");
    }

    private ResultActions view(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(get(SETTINGS).with(caller));
    }

    private ResultActions change(String json, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(put(SETTINGS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .with(caller));
    }

    private static Map<String, Object> settings(ResultActions result) throws Exception {
        return JsonPath.read(body(result.andExpect(jsonPath("$.status").value("200"))), "$.data");
    }

    private int savedSettings() {
        return jdbcTemplate.queryForObject("select count(*) from setting where key = 'NOTIFICATION'", Integer.class);
    }

    /** Everything is on, except for the given type. */
    private static String settingsJson(String changedType, String channels) {
        Map<String, String> all = new LinkedHashMap<>();
        TYPES.forEach(type -> all.put(type, type.equals(changedType) ? channels : ON));
        return all.entrySet().stream()
                .map(type -> "\"%s\": %s".formatted(type.getKey(), type.getValue()))
                .collect(Collectors.joining(", ", "{", "}"));
    }
}
