package com.backend.elearning.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.HandlerExceptionResolver;

class JWTAuthenticationFilterTest {

    private static final String EMAIL = "someone@example.com";

    private final JWTUtil jwtUtil = new JWTUtil();
    private final UserDetailsService userDetailsService = mock();
    private final HandlerExceptionResolver exceptionResolver = mock();
    private final JWTAuthenticationFilter filter =
            new JWTAuthenticationFilter(jwtUtil, userDetailsService, exceptionResolver);

    @BeforeEach
    void setSecret() {
        ReflectionTestUtils.setField(jwtUtil, "SECRET_KEY", "test-secret-test-secret-test-secret-test-secret");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void acceptsACurrentStudentToken() throws Exception {
        Student student = student(1L);

        send(jwtUtil.issueToken(student), student);

        assertAccepted();
    }

    @Test
    void rejectsAStudentTokenIssuedBeforeLoginsWereEnded() throws Exception {
        Student student = student(1L);
        String oldToken = jwtUtil.issueToken(student);
        student.endLogins();

        send(oldToken, student);

        assertRejected();
    }

    @Test
    void rejectsAnOldTokenOfAnotherStudentWithTheSameEmail() throws Exception {
        send(jwtUtil.issueToken(student(1L)), student(2L));

        assertRejected();
    }

    @Test
    void rejectsAStudentTokenIssuedBeforeStampsExisted() throws Exception {
        send(jwtUtil.issueToken(EMAIL, ERole.ROLE_STUDENT.name()), student(1L));

        assertRejected();
    }

    @Test
    void rejectsAStudentTokenForAStaffAccountWithTheSameEmail() throws Exception {
        send(jwtUtil.issueToken(student(1L)), staff());

        assertRejected();
    }

    @Test
    void acceptsAStaffTokenWithoutAStamp() throws Exception {
        send(jwtUtil.issueToken(EMAIL, ERole.ROLE_ADMIN.name()), staff());

        assertAccepted();
    }

    private Student student(Long id) {
        return Student.builder().id(id).email(EMAIL).active(true).build();
    }

    private User staff() {
        return User.builder().email(EMAIL).role(ERole.ROLE_ADMIN).active(true).build();
    }

    private void send(String token, UserDetails account) throws Exception {
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(account);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    private void assertAccepted() {
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo(EMAIL);
        verifyNoInteractions(exceptionResolver);
    }

    private void assertRejected() {
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(exceptionResolver)
                .resolveException(
                        any(),
                        any(),
                        isNull(),
                        argThat(ex -> ex instanceof ApplicationException applicationException
                                && applicationException.getErrorCode() == ErrorCode.INVALID_TOKEN));
    }
}
