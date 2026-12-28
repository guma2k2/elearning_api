package com.backend.elearning.identity.service;

import com.backend.elearning.common.language.LanguageProperties;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.model.User;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The languages that staff users chose. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffLanguages {

    UserRepository userRepository;
    LanguageProperties languages;

    /** Read from the database each time, so a change counts at once. */
    public Locale ofCaller() {
        return userRepository
                .findByEmail(SecurityUtils.currentUserEmail())
                .map(User::getLanguage)
                .orElse(languages.defaultLanguage());
    }
}
