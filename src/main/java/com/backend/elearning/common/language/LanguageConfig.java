package com.backend.elearning.common.language;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** A WebMvcConfigurer, so that tests which load only the controllers have these beans too. */
@Configuration
@EnableConfigurationProperties(LanguageProperties.class)
public class LanguageConfig implements WebMvcConfigurer {

    // Spring only uses a resolver with this name.
    @Bean
    LocaleResolver localeResolver(LanguageProperties languages) {
        return new RequestLanguageResolver(languages);
    }

    @Bean
    Translator translator(MessageSource messageSource) {
        return new Translator(messageSource);
    }
}
