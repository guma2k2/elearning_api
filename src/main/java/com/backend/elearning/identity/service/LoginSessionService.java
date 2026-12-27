package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.identity.internal.AccountCredentials;
import com.backend.elearning.identity.internal.LoginSessionRepository;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.LoginSession;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.SessionVm;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginSessionService implements TokenSessions {

    static final Duration LIFETIME = Duration.ofDays(15);
    static final Duration LAST_SEEN_INTERVAL = Duration.ofMinutes(5);

    LoginSessionRepository loginSessionRepository;
    StudentRepository studentRepository;
    UserRepository userRepository;
    JWTUtil jwtUtil;

    /** Returns the token of a new session. The account must be the one the password was checked against. */
    @Transactional
    public String openWithPassword(UserDetails account, ClientDevice device) {
        String checkedPassword = account.getPassword();
        AccountCredentials current = lockUnchanged(account);
        if (!current.password().equals(checkedPassword)) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        return open(account, device);
    }

    /**
     * Returns the token of a new session. The password is not compared, because the one for the welcome email may be
     * generated while a new student is still logging in.
     */
    @Transactional
    public String openWithProvider(Student student, ClientDevice device) {
        lockUnchanged(student);
        return open(student, device);
    }

    /** Returns the token of a new session. The caller must have locked the account and accepted a code. */
    @Transactional
    public String openWithCode(MfaAccount account, ClientDevice device) {
        return open(account, device);
    }

    /** Ends every session of the student and returns the token of a new one. The caller must have locked the student. */
    @Transactional
    public String replaceAll(Student student, ClientDevice device) {
        endAllOfStudent(student.getId());
        return open(student, device);
    }

    @Transactional
    public void endAllOfStudent(Long studentId) {
        loginSessionRepository.revokeAll(studentId, null, Instant.now());
    }

    @Transactional
    public void endAllOfStaff(Long userId) {
        loginSessionRepository.revokeAll(null, userId, Instant.now());
    }

    /** Used when staff change their own password. The caller must have locked the staff user. */
    @Transactional
    public void endOthersOfStaff(Long userId, UUID keptSessionId) {
        loginSessionRepository.revokeOthers(keptSessionId, null, userId, Instant.now());
    }

    /** The active sessions of the logged-in account, the last used first. */
    @Transactional(readOnly = true)
    public List<SessionVm> getOwn() {
        Owner owner = Owner.of(SecurityUtils.currentAccount());
        UUID currentId = SecurityUtils.currentSessionId();
        return loginSessionRepository.findAllActive(owner.studentId(), owner.userId(), Instant.now()).stream()
                .map(session -> SessionVm.fromModel(session, currentId))
                .toList();
    }

    @Transactional
    public void endOwn(String sessionId) {
        Owner owner = Owner.of(SecurityUtils.currentAccount());
        int ended = loginSessionRepository.revokeOwn(toId(sessionId), owner.studentId(), owner.userId(), Instant.now());
        if (ended == 0) {
            throw new ApplicationException(ErrorCode.SESSION_NOT_FOUND);
        }
    }

    /** Ends every session of the logged-in account except the current one. */
    @Transactional
    public void endOthers() {
        Owner owner = Owner.of(SecurityUtils.currentAccount());
        // Two updates of several sessions could otherwise lock them in a different order and block each other.
        lock(owner);
        loginSessionRepository.revokeOthers(
                SecurityUtils.currentSessionId(), owner.studentId(), owner.userId(), Instant.now());
    }

    @Override
    @Transactional
    public boolean use(UUID sessionId, UserDetails account) {
        Owner owner = Owner.of(account);
        Instant now = Instant.now();
        Optional<LoginSession> session =
                loginSessionRepository.findActive(sessionId, owner.studentId(), owner.userId(), now);
        Instant seenBefore = now.minus(LAST_SEEN_INTERVAL);
        session.filter(active -> active.getLastSeenAt().isBefore(seenBefore))
                .ifPresent(active -> loginSessionRepository.updateLastSeen(sessionId, now, seenBefore));
        return session.isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findActive(Collection<UUID> sessionIds) {
        return loginSessionRepository.findActiveIds(sessionIds, Instant.now());
    }

    @Override
    public String accountKey(UserDetails account) {
        return ((MfaAccount) account).ref().key();
    }

    @Override
    @Transactional
    public void end(UUID sessionId) {
        loginSessionRepository.revoke(sessionId, Instant.now());
    }

    @Scheduled(
            initialDelayString = "${session-clean-up.initial-delay}",
            fixedDelayString = "${session-clean-up.interval}")
    @Transactional
    public void deleteExpired() {
        loginSessionRepository.deleteExpired(Instant.now());
    }

    private String open(UserDetails account, ClientDevice device) {
        Owner owner = Owner.of(account);
        Instant now = Instant.now();
        // A token stores whole seconds, and both must expire at the same time.
        Instant expiresAt = now.truncatedTo(ChronoUnit.SECONDS).plus(LIFETIME);
        LoginSession session = loginSessionRepository.save(LoginSession.builder()
                .student(owner.student())
                .user(owner.user())
                .userAgent(toColumnLength(device.userAgent()))
                .ipAddress(device.ipAddress())
                .lastSeenAt(now)
                .expiresAt(expiresAt)
                .build());
        return jwtUtil.issueToken(account, session.getId(), expiresAt);
    }

    /**
     * Makes the login wait for a change of the same account that is being saved, and fails if it changed the email or
     * the status or turned MFA on. A change that starts later waits for the login and then ends its session.
     */
    private AccountCredentials lockUnchanged(UserDetails account) {
        String checkedEmail = account.getUsername();
        AccountCredentials current = lock(Owner.of(account))
                .filter(credentials -> credentials.email().equals(checkedEmail))
                .orElseThrow(() -> new ApplicationException(ErrorCode.AUTH_ERROR));
        if (!current.active()) {
            throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (current.mfaConfirmedAt() != null) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        return current;
    }

    // Read by a second query, because the locking one returns the account as this request loaded it before.
    private Optional<AccountCredentials> lock(Owner owner) {
        if (owner.student() != null) {
            return studentRepository
                    .findByIdForUpdate(owner.studentId())
                    .flatMap(student -> studentRepository.findCredentials(student.getId()));
        }
        return userRepository
                .findByIdForUpdate(owner.userId())
                .flatMap(user -> userRepository.findCredentials(user.getId()));
    }

    private static UUID toId(String sessionId) {
        try {
            return UUID.fromString(sessionId);
        } catch (IllegalArgumentException _) {
            throw new ApplicationException(ErrorCode.SESSION_NOT_FOUND);
        }
    }

    private static @Nullable String toColumnLength(@Nullable String userAgent) {
        if (userAgent == null || userAgent.length() <= LoginSession.MAX_USER_AGENT_LENGTH) {
            return userAgent;
        }
        return userAgent.substring(0, LoginSession.MAX_USER_AGENT_LENGTH);
    }

    /** Exactly one of the two is set. */
    private record Owner(
            @Nullable Student student, @Nullable User user) {

        static Owner of(UserDetails account) {
            return switch (account) {
                case Student student -> new Owner(student, null);
                case User user -> new Owner(null, user);
                default -> throw new ApplicationException(ErrorCode.UNAUTHORIZED);
            };
        }

        @Nullable
        Long studentId() {
            return student == null ? null : student.getId();
        }

        @Nullable
        Long userId() {
            return user == null ? null : user.getId();
        }
    }
}
