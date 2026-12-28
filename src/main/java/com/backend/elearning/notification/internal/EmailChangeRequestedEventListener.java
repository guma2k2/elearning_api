package com.backend.elearning.notification.internal;

import com.backend.elearning.common.language.Translator;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.service.EmailChangeService;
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
public class EmailChangeRequestedEventListener {

    EmailChangeService emailChangeService;
    MailService mailService;
    Translator translator;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(EmailChangeRequestedEvent event) {
        emailChangeService.findCodes(event.studentId()).ifPresent(codes -> {
            String newEmail = codes.newAddress().email();
            send(codes.currentAddress(), newEmail);
            send(codes.newAddress(), newEmail);
        });
    }

    private void send(StudentSecret secret, String newEmail) {
        mailService.sendTemplatedEmail(
                secret.email(),
                secret.language(),
                translator.translate(secret.language(), MailConstant.Subject.EMAIL_CHANGE),
                MailConstant.Template.EMAIL_CHANGE,
                Map.of(MailConstant.Variable.EMAIL, newEmail, MailConstant.Variable.CODE, secret.value()));
    }
}
