package com.backend.elearning.media.model;

import com.backend.elearning.common.validation.WholeNumberDeserializer;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.annotation.JsonDeserialize;

/** How much storage all media may use together, and the largest video. Stored in this form, and used as request. */
public record MediaStorageSettings(
        @NotNull(message = "{validation.max_total_gb.not_null}")
        @Min(value = 1, message = "{validation.max_total_gb.min}")
        @Max(value = 10_240, message = "{validation.max_total_gb.max}")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxTotalGb,

        // S3 does not accept more than 5 GB in one upload.
        @NotNull(message = "{validation.max_video_mb.not_null}")
        @Min(value = 1, message = "{validation.max_video_mb.min}")
        @Max(value = 5_120, message = "{validation.max_video_mb.max}")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxVideoMb) {

    public static final MediaStorageSettings DEFAULT = new MediaStorageSettings(50, 250);

    public DataSize maxTotalSize() {
        return DataSize.ofGigabytes(maxTotalGb);
    }

    public DataSize maxVideoSize() {
        return DataSize.ofMegabytes(maxVideoMb);
    }

    // Otherwise it would become a field of the stored JSON.
    @JsonIgnore
    @AssertTrue(message = "{validation.max_video_mb.above_total}")
    public boolean isVideoSizeValid() {
        return maxTotalGb == null || maxVideoMb == null || maxVideoSize().compareTo(maxTotalSize()) <= 0;
    }
}
