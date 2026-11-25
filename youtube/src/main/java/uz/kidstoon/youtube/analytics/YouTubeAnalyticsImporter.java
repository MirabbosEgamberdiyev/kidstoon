package uz.kidstoon.youtube.analytics;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.services.youtubeAnalytics.v2.YouTubeAnalytics;
import com.google.api.services.youtubeAnalytics.v2.model.QueryResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.AnalyticsSnapshot;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.AnalyticsSnapshotRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.client.YouTubeServiceFactory;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class YouTubeAnalyticsImporter {

    private final YouTubeChannelRepository channelRepository;
    private final AnalyticsSnapshotRepository snapshotRepository;
    private final GoogleOAuthService oAuthService;
    private final YouTubeServiceFactory serviceFactory;
    private final QuotaManager quotaManager;
    private final YouTubeErrorClassifier errorClassifier;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * Imports daily analytics metrics for all videos in a channel between startDate and endDate.
     */
    @Transactional
    public void importDailyAnalytics(UUID channelId, LocalDate startDate, LocalDate endDate) {
        UUID tenantId = TenantContextHolder.getTenantId().orElse(null);
        YouTubeChannel channel = (tenantId != null
                ? channelRepository.findByIdAndTenantId(channelId, tenantId)
                : channelRepository.findById(channelId))
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found"));

        String gcpProjectId = channel.getAccount().getGcpProjectId();
        // Reserve quota for analytics query (reports.query is typically low cost or separate quota pool)
        if (!quotaManager.reserveQuota(gcpProjectId, "reports.query")) {
            log.warn("Quota limit reached for reports.query on project {}", gcpProjectId);
            return;
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTubeAnalytics analytics = serviceFactory.createAnalyticsClient(accessToken);

            QueryResponse response = analytics.reports()
                    .query()
                    .setIds("channel==" + channel.getChannelId())
                    .setStartDate(startDate.format(DATE_FORMATTER))
                    .setEndDate(endDate.format(DATE_FORMATTER))
                    .setMetrics("views,estimatedMinutesWatched,averageViewDuration,subscribersGained,likes")
                    .setDimensions("video,day")
                    .execute();

            List<List<Object>> rows = response.getRows();
            if (rows == null || rows.isEmpty()) {
                log.info("No analytics rows returned for channel {} from {} to {}",
                        channel.getChannelId(), startDate, endDate);
                return;
            }

            for (List<Object> row : rows) {
                // Expected format: [video_id, day, views, estimatedMinutesWatched, averageViewDuration, subscribersGained, likes]
                if (row.size() < 7) {
                    continue;
                }

                String videoId = String.valueOf(row.get(0));
                LocalDate date = LocalDate.parse(String.valueOf(row.get(1)), DATE_FORMATTER);
                long views = parseLong(row.get(2));
                BigDecimal watchTimeMinutes = parseBigDecimal(row.get(3));
                int avgDurationSec = parseInt(row.get(4));
                int subscribersGained = parseInt(row.get(5));
                int likes = parseInt(row.get(6));

                AnalyticsSnapshot snapshot = snapshotRepository
                        .findByChannelIdAndYoutubeVideoIdAndDate(channel.getId(), videoId, date)
                        .orElseGet(() -> AnalyticsSnapshot.builder()
                                .channel(channel)
                                .youtubeVideoId(videoId)
                                .date(date)
                                .build());

                snapshot.setViews(views);
                snapshot.setWatchTimeMinutes(watchTimeMinutes);
                snapshot.setAvgViewDurationSec(avgDurationSec);
                snapshot.setSubscribersGained(subscribersGained);
                snapshot.setLikes(likes);

                snapshotRepository.save(snapshot);
            }

            log.info("Successfully imported {} analytics records for channel {}", rows.size(), channel.getChannelId());

        } catch (GoogleJsonResponseException e) {
            log.error("Google API error during analytics import for channel {}: {}", channel.getChannelId(), e.getMessage());
            throw errorClassifier.classifyException(e);
        } catch (Exception e) {
            log.error("Failed to import analytics for channel {}", channel.getChannelId(), e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to import analytics: " + e.getMessage(), e);
        }
    }

    private long parseLong(Object obj) {
        if (obj == null) return 0L;
        if (obj instanceof Number num) return num.longValue();
        try {
            return Long.parseLong(obj.toString());
        } catch (Exception e) {
            return 0L;
        }
    }

    private int parseInt(Object obj) {
        if (obj == null) return 0;
        if (obj instanceof Number num) return num.intValue();
        try {
            return Integer.parseInt(obj.toString());
        } catch (Exception e) {
            return 0;
        }
    }

    private BigDecimal parseBigDecimal(Object obj) {
        if (obj == null) return BigDecimal.ZERO;
        if (obj instanceof Number num) return BigDecimal.valueOf(num.doubleValue());
        try {
            return new BigDecimal(obj.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
