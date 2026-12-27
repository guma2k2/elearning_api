package com.backend.elearning.common.security;

import static com.backend.elearning.common.constant.Constants.AUTH.AUTHORIZATION_HEADER;
import static com.backend.elearning.common.constant.Constants.AUTH.BEARER_TOKEN;
import static com.backend.elearning.common.constant.Constants.AUTH.SEPAY_WEBHOOK_PATH;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
@Slf4j
public class JWTAuthenticationFilter extends OncePerRequestFilter {
    private final JWTUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final TokenSessions tokenSessions;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public JWTAuthenticationFilter(
            JWTUtil jwtUtil,
            UserDetailsService userDetailsService,
            TokenSessions tokenSessions,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.tokenSessions = tokenSessions;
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
            authenticate(token);
        } catch (JwtException | IllegalArgumentException | ApplicationException ex) {
            // Raised for a malformed, expired or empty token, a user that no longer exists or is deactivated,
            // or a login that has ended.
            log.warn("Rejected token: {}", ex.getMessage());
            handlerExceptionResolver.resolveException(
                    request, response, null, new ApplicationException(ErrorCode.INVALID_TOKEN));
            return;
        }
        filterChain.doFilter(request, response);
    }

    static @Nullable String bearerToken(HttpServletRequest request) {
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);
        return authHeader != null && authHeader.startsWith(BEARER_TOKEN)
                ? authHeader.substring(BEARER_TOKEN.length())
                : null;
    }

    private void authenticate(String jwt) {
        String subject = jwtUtil.getSubject(jwt);

        if (subject != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = userDetailsService.loadUserByUsername(subject);
            //            log.info(userDetails.getUsername());
            if (!userDetails.isEnabled()) {
                throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
            }
            UUID sessionId = jwtUtil.getSessionId(jwt);
            if (sessionId == null || !tokenSessions.use(sessionId, userDetails)) {
                throw new ApplicationException(ErrorCode.INVALID_TOKEN);
            }
            if (jwtUtil.isTokenValid(jwt, userDetails.getUsername())) {
                UsernamePasswordAuthenticationToken authenticationToken =
                        new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                authenticationToken.setDetails(sessionId);
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
            }
        }
    }
}
