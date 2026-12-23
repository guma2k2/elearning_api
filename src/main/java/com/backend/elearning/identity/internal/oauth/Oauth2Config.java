package com.backend.elearning.identity.internal.oauth;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(Oauth2Properties.class)
public class Oauth2Config {
}
