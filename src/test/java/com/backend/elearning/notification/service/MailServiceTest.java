package com.backend.elearning.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.FakeMailSender;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.Translator;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.api.MfaEnabledEvent;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.EmailChangeCodes;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.service.EmailChangeService;
import com.backend.elearning.identity.service.StudentCredentialService;
import com.backend.elearning.identity.service.TotpService;
import com.backend.elearning.notification.internal.EmailChangeRequestedEventListener;
import com.backend.elearning.notification.internal.MfaEnabledEventListener;
import com.backend.elearning.notification.internal.SocialStudentRegisteredEventListener;
import com.backend.elearning.notification.internal.VerificationCodeRequestedEventListener;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class MailServiceTest {

    private static final String EMAIL = "student@example.com";

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private StudentCredentialService studentCredentialService;

    @Mock
    private EmailChangeService emailChangeService;

    @Mock
    private TotpService totpService;

    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private TemplateEngine templateEngine;
    private Translator translator;
    private MailService mailService;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages/messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        translator = new Translator(messageSource);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.setTemplateEngineMessageSource(messageSource);
        templateEngine = engine;
        lenient().when(mailSender.createMimeMessage()).thenReturn(message);
        mailService = new MailService(mailSender, templateEngine);
    }

    @Test
    void verificationCodeIsEmailed() throws Exception {
        when(studentCredentialService.findVerificationCode(7L))
                .thenReturn(Optional.of(new StudentSecret(EMAIL, "654321", Locale.ENGLISH)));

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
                        new StudentSecret(EMAIL, "111111", Locale.ENGLISH),
                        new StudentSecret("new@example.com", "222222", Locale.ENGLISH))));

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
        when(studentCredentialService.generatePassword(7L))
                .thenReturn(new StudentSecret(EMAIL, "pass<b>word", Locale.ENGLISH));

        new SocialStudentRegisteredEventListener(studentCredentialService, mailService, translator)
                .on(new SocialStudentRegisteredEvent(7L, OauthProvider.GOOGLE));

        verify(mailSender).send(message);
        assertThat(content())
                .contains("Google", EMAIL, HtmlUtils.htmlEscape("pass<b>word"))
                .doesNotContain("pass<b>word", "GitHub");
    }

    @Test
    void failedSendIsReported(CapturedOutput output) {
        when(studentCredentialService.findVerificationCode(7L))
                .thenReturn(Optional.of(new StudentSecret(EMAIL, "654321", Locale.ENGLISH)));
        doThrow(new MailSendException("mail server is down")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> verificationListener().on(new VerificationCodeRequestedEvent(7L)))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.MAIL_SEND_FAILED))
                .hasMessage("Failed to send email");
        assertThat(output).contains("mail server is down");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    en | Account Verification        | Please enter the verification code below | Your new account       | You signed up with
                    vi | Xác minh tài khoản          | Vui lòng nhập mã xác minh bên dưới       | Tài khoản mới của bạn  | Bạn đã đăng ký bằng
                    """)
    void codesAndPasswordsAreInTheLanguageOfTheStudent(
            String language, String codeSubject, String codeText, String welcomeSubject, String welcomeText) {
        FakeMailSender mails = useFakeSender();
        Locale locale = Locale.of(language);
        when(studentCredentialService.findVerificationCode(7L))
                .thenReturn(Optional.of(new StudentSecret(EMAIL, "654321", locale)));
        when(studentCredentialService.generatePassword(7L)).thenReturn(new StudentSecret(EMAIL, "pass-word", locale));

        verificationListener().on(new VerificationCodeRequestedEvent(7L));
        new SocialStudentRegisteredEventListener(studentCredentialService, mailService, translator)
                .on(new SocialStudentRegisteredEvent(7L, OauthProvider.GOOGLE));

        expectMail(mails.to(EMAIL).getFirst(), language, codeSubject, codeText);
        expectMail(mails.to(EMAIL).getLast(), language, welcomeSubject, welcomeText);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    en | Confirm your email change | Code for this address   | Two-step login is turned on     | you need a code
                    vi | Xác nhận đổi email        | Mã của địa chỉ này      | Đăng nhập hai bước đã được bật  | bạn cần một mã
                    """)
    void emailChangesAndTwoStepLoginAreInTheLanguageOfTheOwner(
            String language, String changeSubject, String changeText, String mfaSubject, String mfaText) {
        FakeMailSender mails = useFakeSender();
        Locale locale = Locale.of(language);
        AccountRef owner = new AccountRef(AccountType.STUDENT, 7L);
        when(emailChangeService.findCodes(7L))
                .thenReturn(Optional.of(new EmailChangeCodes(
                        new StudentSecret(EMAIL, "111111", locale),
                        new StudentSecret("new@example.com", "222222", locale))));
        when(totpService.findOwner(owner))
                .thenReturn(Student.builder()
                        .email("mfa@example.com")
                        .language(locale)
                        .build());

        emailChangeListener().on(new EmailChangeRequestedEvent(7L));
        new MfaEnabledEventListener(totpService, mailService, translator).on(new MfaEnabledEvent(owner));

        expectMail(mails.to(EMAIL).getFirst(), language, changeSubject, changeText);
        expectMail(mails.to("new@example.com").getFirst(), language, changeSubject, changeText);
        expectMail(mails.to("mfa@example.com").getFirst(), language, mfaSubject, mfaText);
    }

    /** Its emails are easier to read than the raw message. */
    private FakeMailSender useFakeSender() {
        FakeMailSender fakeSender = new FakeMailSender();
        mailService = new MailService(fakeSender, templateEngine);
        return fakeSender;
    }

    private static void expectMail(FakeMailSender.Mail mail, String language, String subject, String text) {
        assertThat(mail.subject()).isEqualTo(subject);
        // Thymeleaf writes ??key?? for a missing text.
        assertThat(mail.html())
                .contains("lang=\"%s\"".formatted(language), text)
                .doesNotContain("??", "th:");
    }

    private VerificationCodeRequestedEventListener verificationListener() {
        return new VerificationCodeRequestedEventListener(studentCredentialService, mailService, translator);
    }

    private EmailChangeRequestedEventListener emailChangeListener() {
        return new EmailChangeRequestedEventListener(emailChangeService, mailService, translator);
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
