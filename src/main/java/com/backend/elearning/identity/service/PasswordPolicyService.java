package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.PasswordGenerator;
import com.backend.elearning.identity.model.PasswordRequirements;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The only place that decides whether a new password is acceptable. Existing passwords are never checked. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PasswordPolicyService {

    SecuritySettingsService securitySettingsService;
    PasswordGenerator passwordGenerator;

    public PasswordRequirements getRequirements() {
        return PasswordRequirements.of(securitySettingsService.getPasswordPolicy());
    }

    public void requireAcceptable(String newPassword) {
        List<String> unmet = getRequirements().findUnmet(newPassword);
        if (!unmet.isEmpty()) {
            throw new ApplicationException(ErrorCode.PASSWORD_POLICY_VIOLATED, joinToSentence(unmet));
        }
    }

    public String generate() {
        return passwordGenerator.generate(getRequirements());
    }

    private static String joinToSentence(List<String> parts) {
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }
}
