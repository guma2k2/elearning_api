package com.backend.elearning.media.internal;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MediaConstant {

    public static final String STORAGE_PROPERTY = "media.storage";
    public static final String HTTPS_SCHEME = "https";
    public static final Pattern CONTENT_TYPE_PATTERN = Pattern.compile("[a-z0-9.+-]+/[a-z0-9.+-]+");
    public static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";
    public static final String IMAGE_CONTENT_TYPE_PREFIX = "image/";
    public static final String SVG_CONTENT_TYPE_PREFIX = "image/svg";
    public static final String VIDEO_CONTENT_TYPE_PREFIX = "video/";

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Cloudinary {
        public static final String STORAGE = "cloudinary";
        public static final String DELIVERY_HOST = "res.cloudinary.com";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class S3 {
        public static final String STORAGE = "s3";
        public static final String KEY_PREFIX = "media/";
        public static final String CACHE_CONTROL = "public, max-age=86400";
        public static final String ATTACHMENT = "attachment";
        public static final String ANY_ETAG = "*";
        public static final String HOST_HEADER = "host";
        public static final Duration PRESIGNED_UPLOAD_TTL = Duration.ofMinutes(10);
    }
}
