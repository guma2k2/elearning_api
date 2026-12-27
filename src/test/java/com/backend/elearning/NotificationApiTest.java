package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.notification.model.NotificationSettings;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for everything that notifies someone, through the real endpoints and events (spec 015). */
abstract class NotificationApiTest extends SePayApiTest {

    protected static final String PURCHASE_COMPLETED = "PURCHASE_COMPLETED";
    protected static final String NEW_QUESTION = "NEW_QUESTION";
    protected static final String NEW_ANSWER = "NEW_ANSWER";
    protected static final String COURSE_REVIEWED = "COURSE_REVIEWED";
    protected static final String PAYMENT = "PAYMENT_ACTION_REQUIRED";
    protected static final String TITLE = "When does it roll back?";

    @Autowired
    protected FakeMailSender mails;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ApplicationEventPublisher eventPublisher;

    @Autowired
    private SettingStore settingStore;

    protected NotificationClient bell;

    @BeforeEach
    void nameTheStudent() {
        bell = new NotificationClient(mockMvc);
        transaction.executeWithoutResult(_ -> {
            findStudent(enrolledStudent).setFirstName("Tran Thi");
            findStudent(enrolledStudent).setLastName("B");
        });
    }

    /** Other test classes use the same database. */
    @AfterEach
    void restoreDefaults() {
        mails.setBroken(false);
        jdbcTemplate.update("delete from setting where key = 'NOTIFICATION'");
    }

    // --- Actions that notify someone

    protected Long ask(String description) throws Exception {
        return askAs(enrolledStudent, description);
    }

    protected Long askAs(String author, String description) throws Exception {
        return id(sendAs(
                as(author, "STUDENT"), "/api/v1/question-lecture", """
                {"title": "%s", "description": "%s", "lecture_id": %d}""".formatted(TITLE, description, lectureId)));
    }

    protected Long answerAsStudent(String author, Long question, String content) throws Exception {
        return id(sendAs(as(author, "STUDENT"), "/api/v1/student-answer", answerBody(question, content)));
    }

    protected Long answerAsStaff(RequestPostProcessor author, Long question, String content) throws Exception {
        return id(sendAs(author, "/api/v1/user-answer", answerBody(question, content)));
    }

    private static String answerBody(Long question, String content) {
        return """
                {"content": "%s", "question_lecture_id": %d}""".formatted(content, question);
    }

    private ResultActions sendAs(RequestPostProcessor author, String path, String json) throws Exception {
        ResultActions result = mockMvc.perform(
                post(path).contentType(MediaType.APPLICATION_JSON).content(json).with(author));
        result.andExpect(jsonPath("$.status").value("200"));
        return result;
    }

    protected void approve(RequestPostProcessor reviewer) throws Exception {
        setCourseStatus("{\"status\": \"PUBLISHED\"}", reviewer);
    }

    protected void refuse(RequestPostProcessor reviewer, String reason) throws Exception {
        setCourseStatus("{\"status\": \"UNPUBLISHED\", \"reason\": \"%s\"}".formatted(reason), reviewer);
    }

    private void setCourseStatus(String json, RequestPostProcessor reviewer) throws Exception {
        mockMvc.perform(put("/api/v1/admin/courses/{id}/status", courseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(reviewer))
                .andExpect(jsonPath("$.status").value("204"));
    }

    /** A question that nobody was notified about. */
    protected Long saveQuestion() {
        return transaction.execute(_ -> {
            QuestionLecture question = QuestionLecture.builder()
                    .title(TITLE)
                    .description("Saved")
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .student(findStudent(enrolledStudent))
                    .build();
            entityManager.persist(question);
            return question.getId();
        });
    }

    protected void saveSettings(NotificationSettings settings) {
        settingStore.save(SettingGroup.NOTIFICATION, settings, adminId);
    }

    protected void updateStaff(String email, Consumer<User> change) {
        transaction.executeWithoutResult(_ -> change.accept(findStaff(email)));
    }

    // --- What people received

    protected User findStaff(String email) {
        return entityManager
                .createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    protected User admin() {
        return entityManager.find(User.class, adminId);
    }

    protected List<Map<String, Object>> studentData(String email, String type) {
        return bell.data(findStudent(email), type);
    }

    protected List<Map<String, Object>> staffData(String email, String type) {
        return bell.data(findStaff(email), type);
    }

    protected int savedRows(AccountRef account) {
        String column = account.type() == AccountType.STUDENT ? "student_id" : "user_id";
        return jdbcTemplate.queryForObject(
                "select count(*) from notification where %s = ?".formatted(column), Integer.class, account.id());
    }
}
