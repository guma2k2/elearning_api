package com.backend.elearning.notification.internal;

import com.backend.elearning.common.language.Translator;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.service.StudentCredentialService;
import com.backend.elearning.notification.service.MailService;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SocialStudentRegisteredEventListener {

    StudentCredentialService studentCredentialService;
    MailService mailService;
    Translator translator;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(SocialStudentRegisteredEvent event) {
        StudentSecret secret = studentCredentialService.generatePassword(event.studentId());
        mailService.sendTemplatedEmail(
                secret.email(),
                secret.language(),
                translator.translate(secret.language(), MailConstant.Subject.SOCIAL_WELCOME),
                MailConstant.Template.SOCIAL_WELCOME,
                Map.of(
                        MailConstant.Variable.PROVIDER,
                        displayName(event.provider()),
                        MailConstant.Variable.EMAIL,
                        secret.email(),
                        MailConstant.Variable.PASSWORD,
                        secret.value()));
    }

    private String displayName(OauthProvider provider) {
        return switch (provider) {
            case GOOGLE -> "Google";
            case GITHUB -> "GitHub";
        };
    }
}
