package com.backend.elearning.media.internal;

import java.time.Duration;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.util.unit.DataSize;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MediaConstant {

    public static final String HTTPS_SCHEME = "https";
    public static final Pattern CONTENT_TYPE_PATTERN = Pattern.compile("[a-z0-9.+-]{1,127}/[a-z0-9.+-]{1,127}");
    public static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";
    public static final String IMAGE_CONTENT_TYPE_PREFIX = "image/";
    public static final String SVG_CONTENT_TYPE_PREFIX = "image/svg";
    public static final String VIDEO_CONTENT_TYPE_PREFIX = "video/";
    public static final DataSize MAX_IMAGE_SIZE = DataSize.ofMegabytes(5);
    public static final Duration KEPT_UNUSED = Duration.ofDays(1);

    /** Files from before S3 was the only storage. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Cloudinary {
        public static final String DELIVERY_HOST = "res.cloudinary.com";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Video {
        public static final Set<String> CONTENT_TYPES = Set.of("video/mp4", "video/webm");
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class CloudFront {
        public static final String KEY_ALGORITHM = "RSA";
        public static final Pattern PEM_FORMATTING = Pattern.compile("-----[A-Z ]+-----|\\s");
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class S3 {
        public static final String KEY_PREFIX = "media/";
        public static final String VIDEO_KEY_PREFIX = "videos/";
        public static final Pattern PUBLIC_PATH_PATTERN =
                Pattern.compile("/media/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        public static final String CACHE_CONTROL = "public, max-age=86400";
        public static final String ATTACHMENT = "attachment";
        public static final String ANY_ETAG = "*";
        public static final String HOST_HEADER = "host";
        public static final Duration PRESIGNED_UPLOAD_TTL = Duration.ofMinutes(10);
    }
}
