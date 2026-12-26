package com.backend.elearning.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.TestConfig;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.TotpSettings;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@Import(TestConfig.class)
class TotpColumnsTest {

    private static final Instant STARTED = Instant.parse("2026-12-26T10:00:00Z");
    private static final Instant CONFIRMED = Instant.parse("2026-12-26T10:01:00Z");
    private static final TotpSettings SETTINGS = new TotpSettings("encrypted", STARTED, CONFIRMED, 59_000_000L);

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void bothAccountTypesKeepTheirSettings() {
        Student student = student(SETTINGS);
        User staff = staff(SETTINGS);
        entityManager.persist(student);
        entityManager.persist(staff);
        flushAndClear();

        assertThat(entityManager.find(Student.class, student.getId()).getTotp()).isEqualTo(SETTINGS);
        assertThat(entityManager.find(User.class, staff.getId()).getTotp()).isEqualTo(SETTINGS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"student", "\"user\""})
    void removingTheSettingsEmptiesAllFourColumns(String table) {
        Student student = student(SETTINGS);
        User staff = staff(SETTINGS);
        entityManager.persist(student);
        entityManager.persist(staff);
        flushAndClear();
        assertThat(columns(table)).hasSize(4).doesNotContainValue(null);

        entityManager.find(Student.class, student.getId()).setTotp(null);
        entityManager.find(User.class, staff.getId()).setTotp(null);
        flushAndClear();

        assertThat(columns(table))
                .hasSize(4)
                .allSatisfy((_, value) -> assertThat(value).isNull());
    }

    @Test
    void anAccountWithoutMfaHasNoSettings() {
        Student student = student(null);
        entityManager.persist(student);
        flushAndClear();

        assertThat(entityManager.find(Student.class, student.getId()).getTotp()).isNull();
    }

    private Map<String, Object> columns(String table) {
        return jdbcTemplate.queryForMap(
                "select totp_secret_encrypted, totp_setup_started_at, totp_confirmed_at, totp_last_used_step from "
                        + table);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private static Student student(TotpSettings totp) {
        return Student.builder()
                .email("student@example.com")
                .password("hash")
                .totp(totp)
                .build();
    }

    private static User staff(TotpSettings totp) {
        return User.builder()
                .email("staff@example.com")
                .password("hash")
                .role(ERole.ROLE_INSTRUCTOR)
                .totp(totp)
                .build();
    }
}
