package com.backend.elearning.notification.internal;

import com.backend.elearning.common.language.Translator;
import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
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
public class VerificationCodeRequestedEventListener {

    StudentCredentialService studentCredentialService;
    MailService mailService;
    Translator translator;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(VerificationCodeRequestedEvent event) {
        studentCredentialService
                .findVerificationCode(event.studentId())
                .ifPresent(secret -> mailService.sendTemplatedEmail(
                        secret.email(),
                        secret.language(),
                        translator.translate(secret.language(), MailConstant.Subject.VERIFICATION_CODE),
                        MailConstant.Template.VERIFICATION_CODE,
                        Map.of(MailConstant.Variable.CODE, secret.value())));
    }
}
