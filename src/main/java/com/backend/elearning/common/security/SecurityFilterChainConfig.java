package com.backend.elearning.common.security;

import static com.backend.elearning.common.constant.Constants.AUTH.SEPAY_WEBHOOK_PATH;

import com.backend.elearning.common.exception.AuthEntryPointException;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableWebSecurity
public class SecurityFilterChainConfig {

    private final String ROLE_INSTRUCTOR = "INSTRUCTOR";
    private final String ROLE_ADMIN = "ADMIN";
    private final String ROLE_STUDENT = "STUDENT";

    private final AuthenticationProvider authenticationProvider;
    private final JWTAuthenticationFilter jwtAuthenticationFilter;
    private final AuthEntryPointException authenticationEntryPoint;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final SessionLogoutHandler sessionLogoutHandler;

    public SecurityFilterChainConfig(
            AuthenticationProvider authenticationProvider,
            JWTAuthenticationFilter jwtAuthenticationFilter,
            AuthEntryPointException authenticationEntryPoint,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver,
            SessionLogoutHandler sessionLogoutHandler) {
        this.authenticationProvider = authenticationProvider;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.handlerExceptionResolver = handlerExceptionResolver;
        this.sessionLogoutHandler = sessionLogoutHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf((AbstractHttpConfigurer::disable))
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/courses/*/learn")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/category/**",
                                "/api/v1/courses/**",
                                "/api/v1/reviews/search/*",
                                "/api/v1/coupons/code/*",
                                "/api/v1/orders/beseller-courses",
                                "/api/v1/certificates/*",
                                "/api/v1/payments/vn-pay-ipn")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, SEPAY_WEBHOOK_PATH)
                        .permitAll()
                        .requestMatchers(
                                "/api/v1/auth/**",
                                "/ws/**",
                                "/sockjs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/actuator/health/**")
                        .permitAll()
                        .requestMatchers(
                                "/api/v1/users/*",
                                "/api/v1/admin/courses/*/status",
                                "/api/v1/admin/courses/promotions/*")
                        .hasRole(ROLE_ADMIN)
                        .requestMatchers(
                                "/api/v1/admin/courses/**",
                                "/api/v1/admin/sections/**",
                                "/api/v1/admin/lectures/**",
                                "/api/v1/admin/quizzes/**",
                                "/api/v1/admin/questions/**",
                                "/api/v1/admin/videos/**",
                                "/api/v1/statistic/**")
                        .hasAnyRole(ROLE_INSTRUCTOR, ROLE_ADMIN)
                        // Self-service routes: the services restrict non-admins to their own records.
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/users/*")
                        .hasAnyRole(ROLE_INSTRUCTOR, ROLE_ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/reviews/*/status")
                        .hasAnyRole(ROLE_STUDENT, ROLE_ADMIN)
                        // Instructors upload videos, so they may see the limits, but not change them.
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/settings/media-storage")
                        .hasAnyRole(ROLE_INSTRUCTOR, ROLE_ADMIN)
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(ROLE_ADMIN)
                        .requestMatchers("/api/v1/payouts/**")
                        .hasRole(ROLE_INSTRUCTOR)
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/medias/*")
                        .hasRole(ROLE_ADMIN)
                        .requestMatchers(
                                "/api/v1/students/**",
                                "/api/v1/payments/**",
                                "/api/v1/orders/**",
                                "/api/v1/notes/**",
                                "/api/v1/learning-course/**",
                                "/api/v1/learning-lectures/**",
                                "/api/v1/learning-quizzes/**",
                                "/api/v1/certificates/**",
                                "/api/v1/carts/**")
                        .hasRole(ROLE_STUDENT)
                        .anyRequest()
                        .authenticated())
                .sessionManagement(httpSecuritySessionManagementConfigurer ->
                        httpSecuritySessionManagementConfigurer.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e.authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler((request, response, ex) ->
                                handlerExceptionResolver.resolveException(request, response, null, ex)))
                .logout(httpSecurityLogoutConfigurer -> httpSecurityLogoutConfigurer
                        .logoutUrl("/api/v1/auth/logout")
                        .addLogoutHandler(sessionLogoutHandler)
                        .logoutSuccessHandler(
                                (request, response, authentication) -> SecurityContextHolder.clearContext()));
        return http.build();
    }
}
