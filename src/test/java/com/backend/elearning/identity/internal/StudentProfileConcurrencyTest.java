package com.backend.elearning.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.backend.elearning.TestConfig;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.LoginSessionService;
import com.backend.elearning.identity.service.StudentService;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest
@Import({TestConfig.class, StudentServiceImpl.class, LoginSessionService.class, JWTUtil.class})
@TestPropertySource(properties = "jwt.secret=test-secret-test-secret-test-secret-test-secret")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class StudentProfileConcurrencyTest {

    private static final String EMAIL = "current@example.com";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private StudentService studentService;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private Long studentId;

    @BeforeEach
    void saveStudent() {
        studentId = studentRepository
                .save(Student.builder()
                        .email(EMAIL)
                        .password("old_password")
                        .firstName("Old")
                        .active(true)
                        .build())
                .getId();
    }

    @AfterEach
    void cleanUp() {
        executor.shutdownNow();
        studentRepository.deleteAll();
    }

    @Test
    void keepsNewPassword_whenProfileIsSavedDuringThePasswordChange() throws Exception {
        saveProfileDuring("update student set password = 'new_password' where id = ?")
                .get(10, TimeUnit.SECONDS);

        assertThat(storedStudent().getPassword()).isEqualTo("new_password");
        assertThat(storedStudent().getFirstName()).isEqualTo("New");
    }

    @Test
    void keepsNewEmail_whenProfileIsSavedDuringTheEmailChange() {
        Future<UserVm> save = saveProfileDuring("update student set email = 'new@example.com' where id = ?");

        assertThatThrownBy(() -> save.get(10, TimeUnit.SECONDS))
                .cause()
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        assertThat(storedStudent().getEmail()).isEqualTo("new@example.com");
    }

    @Test
    void staysDeactivated_whenProfileIsSavedDuringTheDeactivation() throws Exception {
        saveProfileDuring("update student set active = false where id = ?").get(10, TimeUnit.SECONDS);

        assertThat(storedStudent().isActive()).isFalse();
    }

    @Test
    void keepsLanguageAndTimeZone_whenAProfileWithoutThemIsSavedDuringTheirChange() throws Exception {
        saveProfileDuring("update student set language = 'vi', timezone = 'Asia/Ho_Chi_Minh' where id = ?")
                .get(10, TimeUnit.SECONDS);

        assertThat(storedStudent().getLanguage()).isEqualTo(Locale.of("vi"));
        assertThat(storedStudent().getTimezone()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(storedStudent().getFirstName()).isEqualTo("New");
    }

    @Test
    void lastSaveWins_whenTheSameProfileIsSavedTwiceAtOnce() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Future<?>[] saves = new Future<?>[2];
        transaction.executeWithoutResult(_ -> {
            jdbcTemplate.queryForList("select id from student where id = ? for update", studentId);
            saves[0] = executor.submit(() -> saveProfile("First", "first.png"));
            awaitWaitingSaves(1);
            saves[1] = executor.submit(() -> saveProfile("Second", "second.png"));
            awaitWaitingSaves(2);
        });

        saves[0].get(10, TimeUnit.SECONDS);
        saves[1].get(10, TimeUnit.SECONDS);
        assertThat(storedStudent().getFirstName()).isEqualTo("Second");
        assertThat(storedStudent().getPhoto()).isEqualTo("second.png");
    }

    /** Starts the save while the other change is written but not committed yet. */
    private Future<UserVm> saveProfileDuring(String otherChange) {
        return new TransactionTemplate(transactionManager).execute(_ -> {
            jdbcTemplate.update(otherChange, studentId);
            Future<UserVm> save = executor.submit(() -> saveProfile("New", "new.png"));
            awaitWaitingSaves(1);
            return save;
        });
    }

    private UserVm saveProfile(String firstName, String photo) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(EMAIL, null, ERole.ROLE_STUDENT.name()));
        return studentService.updateProfileStudent(
                new StudentPutVM(studentId, null, firstName, "Doe", null, "MALE", photo, 1, 1, 1990, null, null));
    }

    private void awaitWaitingSaves(int count) {
        await().atMost(TIMEOUT)
                .until(() -> jdbcTemplate.queryForObject(
                                "select count(*) from pg_stat_activity where wait_event_type = 'Lock'", Integer.class)
                        == count);
    }

    private Student storedStudent() {
        return studentRepository.findById(studentId).orElseThrow();
    }
}
