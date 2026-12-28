package com.backend.elearning;

import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Hashes passwords with the lowest strength of BCrypt, because the real one takes about 70 ms each time. */
@TestConfiguration(proxyBeanMethods = false)
public class PasswordTestConfig {

    static final int STRENGTH = 4;

    private static final String BEAN = "passwordEncoder";

    // Replaces the definition, so tests can still spy on the only encoder.
    @Bean
    static BeanDefinitionRegistryPostProcessor weakPasswordEncoder() {
        return registry -> {
            registry.removeBeanDefinition(BEAN);
            registry.registerBeanDefinition(
                    BEAN, new RootBeanDefinition(PasswordEncoder.class, () -> new BCryptPasswordEncoder(STRENGTH)));
        };
    }
}
