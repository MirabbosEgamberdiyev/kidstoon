package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "analytics_snapshot")
public class AnalyticsSnapshot extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "channel_id", nullable = false)
    private YouTubeChannel channel;

    @Column(name = "youtube_video_id", nullable = false, length = 100)
    private String youtubeVideoId;

    @Column(name = "date", nullable = false)
    private LocalDate date;

    @Column(name = "views", nullable = false)
    @Builder.Default
    private Long views = 0L;

    @Column(name = "watch_time_minutes", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal watchTimeMinutes = BigDecimal.ZERO;

    @Column(name = "avg_view_duration_sec", nullable = false)
    @Builder.Default
    private Integer avgViewDurationSec = 0;

    @Column(name = "subscribers_gained", nullable = false)
    @Builder.Default
    private Integer subscribersGained = 0;

    @Column(name = "likes", nullable = false)
    @Builder.Default
    private Integer likes = 0;
}
