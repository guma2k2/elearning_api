package com.backend.elearning.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
import com.backend.elearning.identity.model.EmailChangeCodes;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.service.EmailChangeService;
import com.backend.elearning.identity.service.StudentCredentialService;
import com.backend.elearning.notification.internal.EmailChangeRequestedEventListener;
import com.backend.elearning.notification.internal.SocialStudentRegisteredEventListener;
import com.backend.elearning.notification.internal.VerificationCodeRequestedEventListener;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    private static final String EMAIL = "student@example.com";

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private StudentCredentialService studentCredentialService;

    @Mock
    private EmailChangeService emailChangeService;

    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private MailService mailService;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        lenient().when(mailSender.createMimeMessage()).thenReturn(message);
        mailService = new MailService(mailSender, templateEngine);
    }

    @Test
    void verificationCodeIsEmailed() throws Exception {
        when(studentCredentialService.findVerificationCode(7L))
                .thenReturn(Optional.of(new StudentSecret(EMAIL, "654321")));

        verificationListener().on(new VerificationCodeRequestedEvent(7L));

        verify(mailSender).send(message);
        assertThat(message.getAllRecipients()[0]).hasToString(EMAIL);
        assertThat(content()).contains("654321").doesNotContain("123456");
    }

    @Test
    void nothingIsEmailedForAUsedCode() {
        when(studentCredentialService.findVerificationCode(7L)).thenReturn(Optional.empty());

        verificationListener().on(new VerificationCodeRequestedEvent(7L));

        verifyNoInteractions(mailSender);
    }

    @Test
    void eachAddressGetsItsOwnEmailChangeCode() throws Exception {
        MimeMessage toNewAddress = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message, toNewAddress);
        when(emailChangeService.findCodes(7L))
                .thenReturn(Optional.of(new EmailChangeCodes(
                        new StudentSecret(EMAIL, "111111"), new StudentSecret("new@example.com", "222222"))));

        emailChangeListener().on(new EmailChangeRequestedEvent(7L));

        verify(mailSender).send(message);
        verify(mailSender).send(toNewAddress);
        assertThat(message.getAllRecipients()).extracting(Object::toString).containsExactly(EMAIL);
        assertThat(toNewAddress.getAllRecipients()).extracting(Object::toString).containsExactly("new@example.com");
        assertThat(content(message)).contains("111111", "new@example.com").doesNotContain("222222");
        assertThat(content(toNewAddress)).contains("222222").doesNotContain("111111", EMAIL);
    }

    @Test
    void nothingIsEmailedForAConfirmedEmailChange() {
        when(emailChangeService.findCodes(7L)).thenReturn(Optional.empty());

        emailChangeListener().on(new EmailChangeRequestedEvent(7L));

        verifyNoInteractions(mailSender);
    }

    @Test
    void generatedPasswordIsEmailedAndEscaped() throws Exception {
        when(studentCredentialService.generatePassword(7L)).thenReturn(new StudentSecret(EMAIL, "pass<b>word"));

        new SocialStudentRegisteredEventListener(studentCredentialService, mailService)
                .on(new SocialStudentRegisteredEvent(7L, OauthProvider.GOOGLE));

        verify(mailSender).send(message);
        assertThat(content())
                .contains("Google", EMAIL, HtmlUtils.htmlEscape("pass<b>word"))
                .doesNotContain("pass<b>word", "GitHub");
    }

    @Test
    void failedSendIsReported() {
        when(studentCredentialService.findVerificationCode(7L))
                .thenReturn(Optional.of(new StudentSecret(EMAIL, "654321")));
        doThrow(new MailSendException("mail server is down")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> verificationListener().on(new VerificationCodeRequestedEvent(7L)))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.MAIL_SEND_FAILED));
    }

    private VerificationCodeRequestedEventListener verificationListener() {
        return new VerificationCodeRequestedEventListener(studentCredentialService, mailService);
    }

    private EmailChangeRequestedEventListener emailChangeListener() {
        return new EmailChangeRequestedEventListener(emailChangeService, mailService);
    }

    private String content() throws Exception {
        return content(message);
    }

    private String content(MimeMessage message) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        message.writeTo(output);
        return output.toString(StandardCharsets.UTF_8);
    }
}
