package com.backend.elearning.common.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.config.CorsConfig;
import com.backend.elearning.common.exception.AuthEntryPointException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.controller.SectionController;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.identity.controller.AuthenticationController;
import com.backend.elearning.identity.controller.StudentController;
import com.backend.elearning.identity.controller.UserController;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.SignInSitesConfig;
import com.backend.elearning.identity.internal.oauth.OauthStateCookie;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.OutboundAuthenticationVM;
import com.backend.elearning.identity.model.SocialLoginStart;
import com.backend.elearning.identity.service.AuthenticationService;
import com.backend.elearning.identity.service.SocialLoginService;
import com.backend.elearning.identity.service.StaffAccountService;
import com.backend.elearning.identity.service.StudentAccountService;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.media.controller.MediaController;
import com.backend.elearning.media.service.MediaService;
import com.backend.elearning.payment.controller.PaymentController;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.service.PaymentService;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(
        controllers = {
            AuthenticationController.class,
            UserController.class,
            StudentController.class,
            SectionController.class,
            MediaController.class,
            PaymentController.class
        })
@Import({
    SignInSitesConfig.class,
    SecurityFilterChainConfig.class,
    SessionLogoutHandler.class,
    AuthEntryPointException.class,
    CorsConfig.class
})
class SecurityRulesTest {

    // What a MockMvc request without a User-Agent header comes from.
    private static final ClientDevice DEVICE = new ClientDevice(null, "127.0.0.1");
    private static final UUID SESSION_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @MockitoBean
    private AuthenticationProvider authenticationProvider;

    @MockitoBean
    private AuthenticationService authenticationService;

    @MockitoBean
    private SocialLoginService socialLoginService;

    @MockitoBean
    private OauthStateCookie oauthStateCookie;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private StaffAccountService staffAccountService;

    @MockitoBean
    private StudentService studentService;

    @MockitoBean
    private StudentAccountService studentAccountService;

    @MockitoBean
    private SectionService sectionService;

    @MockitoBean
    private MediaService mediaService;

    @MockitoBean
    private PaymentService paymentService;

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api/v1/admin/users/1",
                "/api/v1/admin/sections/1",
                "/api/v1/medias/1",
                "/api/v1/not-yet-written"
            })
    void anonymousIsRejected(String path) throws Exception {
        mockMvc.perform(delete(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("401"))
                .andExpect(jsonPath("$.data").value(ErrorCode.UNAUTHENTICATED.getCode()));

        verifyNoInteractions(userService, sectionService, mediaService);
    }

    @Test
    void socialLoginIsPublicAndUsesTheStateCookie() throws Exception {
        when(socialLoginService.start("github", ERole.ROLE_STUDENT))
                .thenReturn(new SocialLoginStart("https://login", "state-1"));
        when(oauthStateCookie.create("state-1"))
                .thenReturn(
                        ResponseCookie.from(OauthStateCookie.NAME, "state-1").build());
        when(oauthStateCookie.clear())
                .thenReturn(
                        ResponseCookie.from(OauthStateCookie.NAME, "").maxAge(0).build());

        mockMvc.perform(get("/api/v1/auth/social-login/github").header(SignInSites.HEADER, "http://localhost:3000"))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data").value("https://login"))
                .andExpect(cookie().value(OauthStateCookie.NAME, "state-1"));

        mockMvc.perform(post("/api/v1/auth/outbound")
                        .header(SignInSites.HEADER, "http://localhost:3000")
                        .cookie(new Cookie(OauthStateCookie.NAME, "state-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "code-1", "state": "state-1", "registration_id": "github"}
                                """))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(cookie().maxAge(OauthStateCookie.NAME, 0));
        verify(socialLoginService)
                .authenticate(
                        new OutboundAuthenticationVM("code-1", "state-1", "github"),
                        "state-1",
                        ERole.ROLE_STUDENT,
                        DEVICE,
                        Locale.ENGLISH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "INSTRUCTOR"})
    void userAdministrationIsAdminOnly(String role) throws Exception {
        mockMvc.perform(delete("/api/v1/admin/users/1").with(user("someone").roles(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("403"))
                .andExpect(jsonPath("$.data").value(ErrorCode.UNAUTHORIZED.getCode()));

        verifyNoInteractions(userService);
    }

    @Test
    void adminCanAdministerUsers() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/users/1").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
    }

    @ParameterizedTest
    @MethodSource("studentAccountRequests")
    void staffCannotUseStudentAccountEndpoints(HttpMethod method, String path) throws Exception {
        for (String role : List.of("INSTRUCTOR", "ADMIN")) {
            mockMvc.perform(request(method, path).with(user("staff").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("403"))
                    .andExpect(jsonPath("$.data").value(ErrorCode.UNAUTHORIZED.getCode()));
        }

        verifyNoInteractions(studentService, studentAccountService);
    }

    @ParameterizedTest
    @MethodSource("studentAccountRequests")
    void anonymousCannotUseStudentAccountEndpoints(HttpMethod method, String path) throws Exception {
        mockMvc.perform(request(method, path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("401"))
                .andExpect(jsonPath("$.data").value(ErrorCode.UNAUTHENTICATED.getCode()));

        verifyNoInteractions(studentService, studentAccountService);
    }

    private static Stream<Arguments> studentAccountRequests() {
        return Stream.of(
                Arguments.of(HttpMethod.PUT, "/api/v1/students/profile"),
                Arguments.of(HttpMethod.POST, "/api/v1/students/email/change-request"),
                Arguments.of(HttpMethod.PUT, "/api/v1/students/email"),
                Arguments.of(HttpMethod.PUT, "/api/v1/students/password"));
    }

    @Test
    void studentCanReachTheProfileUpdate() throws Exception {
        mockMvc.perform(updateStudentProfile().with(user("student").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"));

        verify(studentService).updateProfileStudent(any());
    }

    private MockHttpServletRequestBuilder updateStudentProfile() {
        return put("/api/v1/students/profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id": 1, "first_name": "An", "last_name": "Tran"}
                        """);
    }

    @Test
    void sectionsAreForInstructorsNotStudents() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/sections/1").with(user("teacher").roles("INSTRUCTOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        mockMvc.perform(delete("/api/v1/admin/sections/1").with(user("student").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("403"));
    }

    @Test
    void invalidTokenIsReportedInTheBody() throws Exception {
        when(jwtUtil.getSubject("bad-token")).thenThrow(new MalformedJwtException("malformed"));

        mockMvc.perform(delete("/api/v1/admin/users/1").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("401"))
                .andExpect(jsonPath("$.data").value(ErrorCode.INVALID_TOKEN.getCode()));

        verifyNoInteractions(userService);
    }

    @Test
    void deactivatedAccountCannotUseItsToken() throws Exception {
        authenticateTokenAs("admin@example.com", true);

        mockMvc.perform(delete("/api/v1/admin/users/1").header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("401"))
                .andExpect(jsonPath("$.data").value(ErrorCode.INVALID_TOKEN.getCode()));

        verifyNoInteractions(userService);
    }

    @Test
    void activeAccountCanUseItsToken() throws Exception {
        authenticateTokenAs("admin@example.com", false);

        mockMvc.perform(delete("/api/v1/admin/users/1").header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
    }

    private void authenticateTokenAs(String email, boolean disabled) {
        when(jwtUtil.getSubject("token")).thenReturn(email);
        when(jwtUtil.isTokenValid("token", email)).thenReturn(true);
        when(jwtUtil.getSessionId("token")).thenReturn(SESSION_ID);
        when(tokenSessions.use(eq(SESSION_ID), any())).thenReturn(true);
        when(userDetailsService.loadUserByUsername(email))
                .thenReturn(User.withUsername(email)
                        .password("")
                        .roles("ADMIN")
                        .disabled(disabled)
                        .build());
    }

    @Test
    void mediaDeletionIsAdminOnly() throws Exception {
        String path = "/api/v1/medias/" + UUID.randomUUID();
        mockMvc.perform(delete(path).with(user("teacher").roles("INSTRUCTOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("403"));
        verifyNoInteractions(mediaService);

        mockMvc.perform(delete(path).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void ipnIsPublicAndUsesVnPayResponseFormat() throws Exception {
        when(paymentService.confirmPayment(any())).thenReturn(PaymentConfirmation.INVALID_SIGNATURE);

        mockMvc.perform(get("/api/v1/payments/vn-pay-ipn").param("vnp_TxnRef", "x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"))
                .andExpect(jsonPath("$.Message").value("Invalid signature"));
    }
}
