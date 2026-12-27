package com.backend.elearning;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Without it, every email would try to reach a real server, and its event would stay unfinished. */
@TestConfiguration(proxyBeanMethods = false)
public class MailTestConfig {

    @Bean
    FakeMailSender mailSender() {
        return new FakeMailSender();
    }
}
