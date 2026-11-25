package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "tenant")
public class Tenant extends BaseEntity {

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32)
    @Builder.Default
    private TenantType type = TenantType.PERSONAL;

    @Column(name = "plan_id", nullable = false, length = 64)
    @Builder.Default
    private String planId = "free";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    private TenantStatus status = TenantStatus.ACTIVE;

    @Column(name = "country", nullable = false, length = 10)
    @Builder.Default
    private String country = "UZ";

    @Column(name = "moderation_violation_count", nullable = false)
    @Builder.Default
    private int moderationViolationCount = 0;

    @Column(name = "flagged_for_review", nullable = false)
    @Builder.Default
    private boolean flaggedForReview = false;

    @Column(name = "concurrency_limit", nullable = false)
    @Builder.Default
    private int concurrencyLimit = 2;

    @Column(name = "daily_youtube_uploads_limit", nullable = false)
    @Builder.Default
    private int dailyYoutubeUploadsLimit = 10;
}
