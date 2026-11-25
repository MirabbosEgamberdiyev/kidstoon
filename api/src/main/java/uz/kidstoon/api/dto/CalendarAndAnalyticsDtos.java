package uz.kidstoon.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.VideoFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CalendarAndAnalyticsDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PublishSlotRequest {
        @NotNull
        private UUID channelId;

        @NotBlank
        private String cronExpression;

        private String timezone;

        private VideoFormat format;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PublishSlotResponse {
        private UUID id;
        private UUID channelId;
        private String channelTitle;
        private String cronExpression;
        private String timezone;
        private VideoFormat format;
        private boolean active;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RescheduleRequest {
        @NotNull
        private Instant publishAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyMetricResponse {
        private LocalDate date;
        private String youtubeVideoId;
        private long views;
        private BigDecimal watchTimeMinutes;
        private int avgViewDurationSec;
        private int subscribersGained;
        private int likes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChannelAnalyticsResponse {
        private UUID channelId;
        private String channelTitle;
        private long totalViews;
        private BigDecimal totalWatchTimeMinutes;
        private int totalSubscribersGained;
        @Builder.Default
        private List<DailyMetricResponse> dailyMetrics = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuditLogResponse {
        private UUID id;
        private String actorEmail;
        private String action;
        private String entityType;
        private String entityId;
        private String beforeJson;
        private String afterJson;
        private String ip;
        private Instant at;
    }
}
