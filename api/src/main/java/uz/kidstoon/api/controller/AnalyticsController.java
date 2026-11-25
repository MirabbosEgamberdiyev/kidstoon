package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.ChannelAnalyticsResponse;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.DailyMetricResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.AnalyticsSnapshot;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.AnalyticsSnapshotRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.analytics.YouTubeAnalyticsImporter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "Analytics", description = "YouTube Analytics reports and performance statistics")
@RestController
@RequestMapping("/api/v1/analytics")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsSnapshotRepository snapshotRepository;
    private final YouTubeChannelRepository channelRepository;
    private final YouTubeAnalyticsImporter analyticsImporter;

    @Operation(summary = "Get daily performance analytics for a channel over date range")
    @GetMapping("/channel/{channelId}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<ChannelAnalyticsResponse> getChannelAnalytics(
            @PathVariable UUID channelId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        YouTubeChannel channel = channelRepository.findByIdAndTenantId(channelId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found: " + channelId));

        LocalDate startDate = (start != null) ? start : LocalDate.now().minusDays(30);
        LocalDate endDate = (end != null) ? end : LocalDate.now();

        List<AnalyticsSnapshot> snapshots = snapshotRepository
                .findByChannelIdAndDateBetweenOrderByDateAsc(channelId, startDate, endDate);

        long totalViews = 0L;
        BigDecimal totalWatchTime = BigDecimal.ZERO;
        int totalSubscribers = 0;

        List<DailyMetricResponse> dailyMetrics = snapshots.stream()
                .map(s -> DailyMetricResponse.builder()
                        .date(s.getDate())
                        .youtubeVideoId(s.getYoutubeVideoId())
                        .views(s.getViews())
                        .watchTimeMinutes(s.getWatchTimeMinutes())
                        .avgViewDurationSec(s.getAvgViewDurationSec())
                        .subscribersGained(s.getSubscribersGained())
                        .likes(s.getLikes())
                        .build())
                .toList();

        for (AnalyticsSnapshot s : snapshots) {
            totalViews += s.getViews();
            if (s.getWatchTimeMinutes() != null) {
                totalWatchTime = totalWatchTime.add(s.getWatchTimeMinutes());
            }
            totalSubscribers += s.getSubscribersGained();
        }

        return ResponseEntity.ok(ChannelAnalyticsResponse.builder()
                .channelId(channel.getId())
                .channelTitle(channel.getTitle())
                .totalViews(totalViews)
                .totalWatchTimeMinutes(totalWatchTime)
                .totalSubscribersGained(totalSubscribers)
                .dailyMetrics(dailyMetrics)
                .build());
    }

    @Operation(summary = "Manually trigger analytics sync from YouTube API for a channel")
    @PostMapping("/channel/{channelId}/sync")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    public ResponseEntity<Void> syncChannelAnalytics(
            @PathVariable UUID channelId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        LocalDate startDate = (start != null) ? start : LocalDate.now().minusDays(7);
        LocalDate endDate = (end != null) ? end : LocalDate.now();

        analyticsImporter.importDailyAnalytics(channelId, startDate, endDate);
        return ResponseEntity.ok().build();
    }
}
