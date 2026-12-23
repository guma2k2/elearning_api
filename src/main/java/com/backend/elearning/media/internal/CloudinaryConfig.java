package com.backend.elearning.media.internal;

import com.cloudinary.Cloudinary;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(
        name = MediaConstant.STORAGE_PROPERTY,
        havingValue = MediaConstant.Cloudinary.STORAGE,
        matchIfMissing = true)
public class CloudinaryConfig {
    @Value("${spring.cloudinary.name}")
    private String CLOUD_NAME;

    @Value("${spring.cloudinary.api.key}")
    private String API_KEY;

    @Value("${spring.cloudinary.api.secret}")
    private String API_SECRET;

    @Bean
    public Cloudinary cloudinary() {
        Map<String, String> config = new HashMap<>();
        config.put("cloud_name", CLOUD_NAME);
        config.put("api_key", API_KEY);
        config.put("api_secret", API_SECRET);
        return new Cloudinary(config);
    }
}
