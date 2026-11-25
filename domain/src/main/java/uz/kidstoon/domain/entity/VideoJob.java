package uz.kidstoon.domain.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "video_job")
public class VideoJob extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "series_id")
    private Series series;

    @Column(name = "topic", nullable = false, length = 500)
    private String topic;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "languages", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> languages = new ArrayList<>();

    @Column(name = "duration_sec", nullable = false)
    private Integer durationSec;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "style_id")
    private StylePreset style;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private JobStatus status = JobStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", nullable = false, length = 50)
    @Builder.Default
    private StageType currentStage = StageType.SCRIPT;

    @Enumerated(EnumType.STRING)
    @Column(name = "publish_mode", nullable = false, length = 50)
    @Builder.Default
    private PublishMode publishMode = PublishMode.REQUIRE_APPROVAL;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "requested_formats", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> requestedFormats = new ArrayList<>();

    @Column(name = "budget_limit_usd", nullable = false, precision = 10, scale = 4)
    @Builder.Default
    private BigDecimal budgetLimitUsd = new BigDecimal("5.0000");

    @Column(name = "cost_usd", nullable = false, precision = 10, scale = 4)
    @Builder.Default
    private BigDecimal costUsd = BigDecimal.ZERO;

    @Column(name = "credits_reserved", nullable = false)
    @Builder.Default
    private Long creditsReserved = 0L;

    @Column(name = "credits_charged", nullable = false)
    @Builder.Default
    private Long creditsCharged = 0L;

    @Column(name = "moderation_reason", columnDefinition = "TEXT")
    private String moderationReason;

    @Column(name = "script_approved", nullable = false)
    @Builder.Default
    private boolean scriptApproved = true;

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private int priority = 5;

    @Column(name = "requires_script_review", nullable = false)
    @Builder.Default
    private boolean requiresScriptReview = false;

    @Column(name = "characters_completed", nullable = false)
    @Builder.Default
    private boolean charactersCompleted = false;

    @Column(name = "music_completed", nullable = false)
    @Builder.Default
    private boolean musicCompleted = false;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private AppUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private AppUser approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "job", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<JobStageRun> stageRuns = new ArrayList<>();

    @OneToMany(mappedBy = "job", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Asset> assets = new ArrayList<>();

    @OneToMany(mappedBy = "job", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<DistributionTarget> distributionTargets = new ArrayList<>();

    public void addCost(BigDecimal delta) {
        if (delta != null) {
            this.costUsd = (this.costUsd == null ? BigDecimal.ZERO : this.costUsd).add(delta);
        }
    }
}
