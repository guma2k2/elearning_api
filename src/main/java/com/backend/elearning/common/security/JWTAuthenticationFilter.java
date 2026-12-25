package com.backend.elearning.common.security;

import static com.backend.elearning.common.constant.Constants.AUTH.AUTHORIZATION_HEADER;
import static com.backend.elearning.common.constant.Constants.AUTH.BEARER_TOKEN;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
@Slf4j
public class JWTAuthenticationFilter extends OncePerRequestFilter {
    private final JWTUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public JWTAuthenticationFilter(
            JWTUtil jwtUtil,
            UserDetailsService userDetailsService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);

        if (authHeader == null || !authHeader.startsWith(BEARER_TOKEN)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            authenticate(request, authHeader.substring(BEARER_TOKEN.length()));
        } catch (JwtException | IllegalArgumentException | ApplicationException ex) {
            // Raised for a malformed, expired or empty token, a user that no longer exists or is deactivated,
            // or a student whose email or password has changed since.
            log.warn("Rejected token: {}", ex.getMessage());
            handlerExceptionResolver.resolveException(
                    request, response, null, new ApplicationException(ErrorCode.INVALID_TOKEN));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String jwt) {
        String subject = jwtUtil.getSubject(jwt);

        if (subject != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = userDetailsService.loadUserByUsername(subject);
            //            log.info(userDetails.getUsername());
            if (!userDetails.isEnabled()) {
                throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
            }
            String expectedStamp = userDetails instanceof TokenStampedUser user ? user.getTokenStamp() : null;
            if (!Objects.equals(expectedStamp, jwtUtil.getTokenStamp(jwt))) {
                throw new ApplicationException(ErrorCode.INVALID_TOKEN);
            }
            if (jwtUtil.isTokenValid(jwt, userDetails.getUsername())) {
                UsernamePasswordAuthenticationToken authenticationToken =
                        new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
            }
        }
    }
}
