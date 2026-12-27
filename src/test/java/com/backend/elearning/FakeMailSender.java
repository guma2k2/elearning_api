package com.backend.elearning;

import jakarta.mail.BodyPart;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Keeps the emails instead of sending them. Shared by all tests of a context, so look them up by address. */
public class FakeMailSender extends JavaMailSenderImpl {

    private final List<Mail> sent = new CopyOnWriteArrayList<>();
    private final AtomicInteger failures = new AtomicInteger();
    private volatile boolean broken;

    public record Mail(String to, String subject, String html) {}

    public void setBroken(boolean broken) {
        this.broken = broken;
        failures.set(0);
    }

    public int failures() {
        return failures.get();
    }

    public List<Mail> to(String email) {
        return sent.stream().filter(mail -> mail.to().equals(email)).toList();
    }

    @Override
    protected void doSend(MimeMessage[] messages, Object @Nullable [] originalMessages) {
        if (broken) {
            failures.incrementAndGet();
            throw new MailSendException("The mail server is down");
        }
        for (MimeMessage message : messages) {
            sent.add(read(message));
        }
    }

    private static Mail read(MimeMessage message) {
        try {
            // Like a real transport, which writes the headers.
            message.saveChanges();
            return new Mail(message.getAllRecipients()[0].toString(), message.getSubject(), html(message.getContent()));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (MessagingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String html(Object content) throws MessagingException, IOException {
        if (content instanceof Multipart parts) {
            StringBuilder all = new StringBuilder();
            for (int i = 0; i < parts.getCount(); i++) {
                BodyPart part = parts.getBodyPart(i);
                all.append(html(part.getContent()));
            }
            return all.toString();
        }
        return content.toString();
    }
}
