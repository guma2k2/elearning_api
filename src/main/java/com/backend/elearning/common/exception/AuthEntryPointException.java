package com.backend.elearning.common.exception;

import com.backend.elearning.common.language.Translator;
import com.backend.elearning.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.LocaleResolver;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class AuthEntryPointException implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;
    private final Translator translator;
    private final LocaleResolver localeResolver;

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        ErrorCode errorCode = ErrorCode.UNAUTHENTICATED;
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ApiResponse<String> apiResponse =
                ApiResponse.error(errorCode, translator.translate(localeResolver.resolveLocale(request), errorCode));
        response.getWriter().write(jsonMapper.writeValueAsString(apiResponse));
        response.flushBuffer();
    }
}
