package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.websocket.QuestionChannelAccess;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** Without a connection, because a student who shares an email with staff cannot connect at all (spec 015). */
class QuestionChannelAccessTest extends CourseApiTest {

    @Autowired
    private QuestionChannelAccess access;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theRoleDecidesTogetherWithTheEmail() {
        Long question = saveQuestion();

        assertThatCode(() -> require(question, owner, "ROLE_INSTRUCTOR")).doesNotThrowAnyException();
        assertThatCode(() -> require(question, enrolledStudent, "ROLE_STUDENT")).doesNotThrowAnyException();
        assertThat(refusal(question, owner, "ROLE_STUDENT")).isEqualTo(ErrorCode.COURSE_NOT_ENROLLED);
        assertThat(refusal(question, enrolledStudent, "ROLE_INSTRUCTOR")).isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    private ErrorCode refusal(Long question, String email, String role) {
        return catchThrowableOfType(ApplicationException.class, () -> require(question, email, role))
                .getErrorCode();
    }

    private void require(Long question, String email, String role) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, role));
        access.requireAccess(question);
    }

    private Long saveQuestion() {
        return transaction.execute(_ -> {
            QuestionLecture question = QuestionLecture.builder()
                    .title("Before")
                    .student(findStudent(enrolledStudent))
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .build();
            entityManager.persist(question);
            return question.getId();
        });
    }
}
