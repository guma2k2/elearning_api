package com.backend.elearning.common.security;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SecurityUtils {

    public static String currentUserEmail() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    public static void requireCurrentUser(String ownerEmail) {
        if (!currentUserEmail().equals(ownerEmail)) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
    }

    public static boolean currentUserHasAuthority(String authority) {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
    }
}
