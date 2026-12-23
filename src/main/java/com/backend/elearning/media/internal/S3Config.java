package com.backend.elearning.media.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Credentials come from the AWS default chain: a local profile, or an IAM role on a server. */
@Configuration
@EnableConfigurationProperties(S3Properties.class)
@ConditionalOnProperty(name = MediaConstant.STORAGE_PROPERTY, havingValue = MediaConstant.S3.STORAGE)
public class S3Config {

    @Bean
    public S3Client s3Client(S3Properties properties) {
        return S3Client.builder().region(Region.of(properties.region())).build();
    }

    @Bean
    public S3Presigner s3Presigner(S3Properties properties) {
        return S3Presigner.builder().region(Region.of(properties.region())).build();
    }
}
