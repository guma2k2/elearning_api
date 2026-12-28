package com.backend.elearning.notification.internal;

import com.backend.elearning.common.language.Translator;
import com.backend.elearning.identity.api.MfaEnabledEvent;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.service.TotpService;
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
public class MfaEnabledEventListener {

    TotpService totpService;
    MailService mailService;
    Translator translator;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(MfaEnabledEvent event) {
        MfaAccount owner = totpService.findOwner(event.account());
        mailService.sendTemplatedEmail(
                owner.getUsername(),
                owner.getLanguage(),
                translator.translate(owner.getLanguage(), MailConstant.Subject.MFA_ENABLED),
                MailConstant.Template.MFA_ENABLED,
                Map.of());
    }
}
