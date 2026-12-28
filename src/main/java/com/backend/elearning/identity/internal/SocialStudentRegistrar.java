package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.Student;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SocialStudentRegistrar {

    static final int MAX_NAME_LENGTH = 20;

    StudentRepository studentRepository;
    PasswordEncoder passwordEncoder;
    ApplicationEventPublisher eventPublisher;

    /** The password saved here is known to nobody. The listener of the event replaces it and emails the new one. */
    @Transactional
    public Student register(OauthUserInfo userInfo, OauthProvider provider, Locale language) {
        Student student = studentRepository.save(Student.builder()
                .active(true)
                .emailVerified(true)
                .firstName(toColumnLength(userInfo.firstName()))
                .lastName(toColumnLength(userInfo.lastName()))
                .email(userInfo.email())
                .photo(userInfo.photo())
                .language(language)
                .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                .build());
        eventPublisher.publishEvent(new SocialStudentRegisteredEvent(student.getId(), provider));
        return student;
    }

    private String toColumnLength(String name) {
        if (name == null) {
            return "";
        }
        return name.length() <= MAX_NAME_LENGTH ? name : name.substring(0, MAX_NAME_LENGTH);
    }
}
