package com.backend.elearning.media.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A lecture video. The id is also the name of its file in the storage. */
@Entity
@Table(name = "video")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class Video extends AbstractAuditEntity {

    @Id
    private UUID id;

    /** Null after the account was deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User uploadedBy;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false, length = 50)
    private String contentType;

    private long sizeBytes;

    /** Null until the upload was confirmed. Only then can a lecture use the video. */
    private LocalDateTime uploadedAt;

    /** When the system first saw that no visible lecture uses the video. Null means in use. */
    private LocalDateTime unusedSince;

    /** Set when the deletion starts. The row stays until the file is gone. */
    private LocalDateTime deletedAt;
}
