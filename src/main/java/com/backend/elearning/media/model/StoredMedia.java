package com.backend.elearning.media.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** An uploaded video, image or file. The id is also the name of its file in the storage. */
@Entity
@Table(name = "media")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class StoredMedia extends AbstractAuditEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EMediaType type;

    /** Only for videos. Null after the account was deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User uploadedBy;

    /** Only for videos. */
    private String fileName;

    @Column(nullable = false)
    private String contentType;

    private long sizeBytes;

    /** Only for videos. Null until the upload was confirmed. Only then can a lecture use the video. */
    private Instant uploadedAt;

    /** When the system first saw that nothing uses the media. Null means in use. */
    private Instant unusedSince;

    /** Set when the deletion starts. The row stays until the file is gone. */
    private Instant deletedAt;
}
