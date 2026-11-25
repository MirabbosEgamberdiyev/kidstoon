package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "distribution_target")
public class DistributionTarget extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id", nullable = false)
    private VideoJob job;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "channel_id", nullable = false)
    private YouTubeChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 30)
    private VideoFormat format;

    @Column(name = "language", nullable = false, length = 10)
    private String language;

    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Column(name = "description", nullable = false, length = 5000)
    private String description;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "tags", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @Column(name = "category_id", nullable = false, length = 20)
    @Builder.Default
    private String categoryId = "1";

    @Column(name = "privacy_status", nullable = false, length = 30)
    @Builder.Default
    private String privacyStatus = "private";

    @Column(name = "publish_at")
    private Instant publishAt;

    @Column(name = "made_for_kids", nullable = false)
    @Builder.Default
    private boolean madeForKids = true;

    @Column(name = "contains_synthetic_media", nullable = false)
    @Builder.Default
    private boolean containsSyntheticMedia = true;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "playlist_ids", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> playlistIds = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private DistributionStatus status = DistributionStatus.PLANNED;

    @Column(name = "youtube_video_id", length = 100)
    private String youtubeVideoId;

    @Column(name = "upload_session_uri", columnDefinition = "TEXT")
    private String uploadSessionUri;

    @Column(name = "bytes_uploaded", nullable = false)
    @Builder.Default
    private Long bytesUploaded = 0L;

    @Column(name = "attempt", nullable = false)
    @Builder.Default
    private Integer attempt = 0;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "takedown_flagged", nullable = false)
    @Builder.Default
    private boolean takedownFlagged = false;

    @Column(name = "takedown_reason", columnDefinition = "TEXT")
    private String takedownReason;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 64)
    private String idempotencyKey;
}
