package com.backend.elearning.identity.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.oauth.OauthStateCookie;
import com.backend.elearning.identity.model.AuthenticationPostVm;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.OutboundAuthenticationVM;
import com.backend.elearning.identity.model.RegistrationPostVm;
import com.backend.elearning.identity.model.ResetPasswordVM;
import com.backend.elearning.identity.model.SocialLoginStart;
import com.backend.elearning.identity.model.VerifyStudentVM;
import com.backend.elearning.identity.service.AuthenticationService;
import com.backend.elearning.identity.service.SocialLoginService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.data.repository.query.Param;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequestMapping(value = "/api/v1/auth")
@RestController
@Validated
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private final SocialLoginService socialLoginService;
    private final OauthStateCookie oauthStateCookie;
    private final SignInSites signInSites;

    public AuthenticationController(
            AuthenticationService authenticationService,
            SocialLoginService socialLoginService,
            OauthStateCookie oauthStateCookie,
            SignInSites signInSites) {
        this.authenticationService = authenticationService;
        this.socialLoginService = socialLoginService;
        this.oauthStateCookie = oauthStateCookie;
        this.signInSites = signInSites;
    }

    @PostMapping("/forgotpassword")
    @Operation(
            method = "POST",
            summary = "Recover password",
            description = "Send a request via this API to send an email to recover password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Param("email") String email) {
        authenticationService.forgotPassword(email);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/password")
    @Operation(
            method = "PUT",
            summary = "Update password",
            description = "Send a request via this API to update password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ResetPasswordVM request) {
        authenticationService.updatePassword(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/social-login/{registrationId}")
    @Operation(
            method = "GET",
            summary = "Start social login",
            description = "Send a request via this API to get the login address of Google or GitHub")
    public ResponseEntity<ApiResponse<String>> startSocialLogin(
            @RequestHeader(value = SignInSites.HEADER, required = false) String siteOrigin,
            @PathVariable("registrationId") String registrationId) {
        SocialLoginStart start = socialLoginService.start(registrationId, signInSites.requireRole(siteOrigin));
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        oauthStateCookie.create(start.state()).toString())
                .body(ApiResponse.success(start.authorizationUrl()));
    }

    @PostMapping("/outbound")
    @Operation(
            method = "POST",
            summary = "Finish social login",
            description = "Send a request via this API to sign in with the code from Google or GitHub")
    public ResponseEntity<ApiResponse<AuthenticationVm>> socialLogin(
            @RequestHeader(value = SignInSites.HEADER, required = false) String siteOrigin,
            @CookieValue(value = OauthStateCookie.NAME, required = false) String savedState,
            @Valid @RequestBody OutboundAuthenticationVM request,
            HttpServletRequest httpRequest,
            HttpServletResponse response,
            Locale language) {
        // Set before signing in, so a failed attempt clears the cookie too.
        response.addHeader(HttpHeaders.SET_COOKIE, oauthStateCookie.clear().toString());
        return ResponseEntity.ok(ApiResponse.success(socialLoginService.authenticate(
                request, savedState, signInSites.requireRole(siteOrigin), ClientDevice.from(httpRequest), language)));
    }

    @PostMapping("/outbound/authentication")
    ResponseEntity<ApiResponse<AuthenticationVm>> outboundAuthenticate(
            @RequestHeader(value = SignInSites.HEADER, required = false) String siteOrigin,
            @RequestParam("code") String code,
            HttpServletRequest httpRequest,
            Locale language) {
        AuthenticationVm result = socialLoginService.authenticateWithGoogle(
                code, signInSites.requireRole(siteOrigin), ClientDevice.from(httpRequest), language);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PostMapping("/login")
    @Operation(
            method = "POST",
            summary = "Send request to sign in system",
            description = "Send a request via this API to login")
    public ResponseEntity<ApiResponse<AuthenticationVm>> login(
            @RequestHeader(value = SignInSites.HEADER, required = false) String siteOrigin,
            @RequestBody AuthenticationPostVm request,
            HttpServletRequest httpRequest) {
        AuthenticationVm response = authenticationService.login(
                request, signInSites.requireRole(siteOrigin), ClientDevice.from(httpRequest));
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/register")
    @Operation(
            method = "POST",
            summary = "Send request to create new user",
            description = "Send a request via this API to create new user")
    public ResponseEntity<ApiResponse<AuthenticationVm>> register(
            @RequestHeader(value = SignInSites.HEADER, required = false) String siteOrigin,
            @Valid @RequestBody RegistrationPostVm request,
            Locale language) {
        AuthenticationVm response =
                authenticationService.register(request, signInSites.requireRole(siteOrigin), language);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<String>> verify(@RequestBody VerifyStudentVM request) {
        String response = authenticationService.verify(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/resend")
    @Operation(
            method = "POST",
            summary = "Resend verificationCode to recover password user",
            description = "Send a request via this API to resend token")
    public ResponseEntity<ApiResponse<?>> resendVerificationCode(@RequestParam String email) {
        authenticationService.resendVerificationCode(email);
        return ResponseEntity.ok(ApiResponse.success("Verification code sent"));
    }
}
