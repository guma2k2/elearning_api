package com.backend.elearning.common.security;

import static com.backend.elearning.common.constant.Constants.AUTH.AUTHORIZATION_HEADER;
import static com.backend.elearning.common.constant.Constants.AUTH.SEPAY_WEBHOOK_PATH;

import com.backend.elearning.common.exception.ApplicationException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
public class JWTAuthenticationFilter extends OncePerRequestFilter {
    private final TokenAuthenticator tokenAuthenticator;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public JWTAuthenticationFilter(
            JWTUtil jwtUtil,
            UserDetailsService userDetailsService,
            TokenSessions tokenSessions,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.tokenAuthenticator = new TokenAuthenticator(jwtUtil, userDetailsService, tokenSessions);
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    /** The webhook checks its own key, and answers with HTTP 401 instead of an ApiResponse. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SEPAY_WEBHOOK_PATH.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = bearerToken(request);

        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            SecurityContextHolder.getContext().setAuthentication(tokenAuthenticator.authenticate(token));
        } catch (ApplicationException ex) {
            handlerExceptionResolver.resolveException(request, response, null, ex);
            return;
        }
        filterChain.doFilter(request, response);
    }

    static @Nullable String bearerToken(HttpServletRequest request) {
        return TokenAuthenticator.bearerToken(request.getHeader(AUTHORIZATION_HEADER));
    }
}
