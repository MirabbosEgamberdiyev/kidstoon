package uz.kidstoon.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.NotificationType;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.VideoFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class AdministrationAndContentDtos {

    // --- Series DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SeriesResponse {
        private UUID id;
        private String title;
        private String description;
        private UUID defaultStyleId;
        private String defaultStyleName;
        private int characterCount;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateSeriesRequest {
        @NotBlank(message = "Title is required")
        private String title;
        private String description;
        private UUID defaultStyleId;
    }

    // --- Style Preset DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StylePresetResponse {
        private UUID id;
        private String name;
        private String imageStyleSuffix;
        private String negativePrompt;
        private String motionPrompt;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateStylePresetRequest {
        @NotBlank(message = "Style preset name is required")
        private String name;
        @NotBlank(message = "Image style suffix is required")
        private String imageStyleSuffix;
        private String negativePrompt;
        private String motionPrompt;
    }

    // --- Cartoon Character DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CharacterResponse {
        private UUID id;
        private UUID seriesId;
        private String seriesTitle;
        private String name;
        private String visualDescriptionEn;
        private UUID referenceAssetId;
        private String referenceAssetUrl;
        private Long seed;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateCharacterRequest {
        @NotNull(message = "Series ID is required")
        private UUID seriesId;
        @NotBlank(message = "Character name is required")
        private String name;
        @NotBlank(message = "Visual description in English is required")
        private String visualDescriptionEn;
        private UUID referenceAssetId;
        private Long seed;
    }

    // --- Distribution Target DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetDetailResponse {
        private UUID id;
        private UUID jobId;
        private UUID channelId;
        private String channelTitle;
        private VideoFormat format;
        private String language;
        private DistributionStatus status;
        private PublishMode publishMode;
        private Instant scheduledPublishAt;
        private String youtubeVideoId;
        private String youtubeVideoUrl;
        private String errorMessage;
        private Instant publishedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RescheduleTargetRequest {
        @NotNull(message = "Scheduled time is required")
        private Instant scheduledPublishAt;
    }

    // --- Notification DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationResponse {
        private UUID id;
        private NotificationType type;
        private String title;
        private String message;
        private String link;
        private boolean read;
        private Instant createdAt;
    }

    // --- Cost Report DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CostSummaryResponse {
        private BigDecimal totalCostUsd;
        private BigDecimal llmCostUsd;
        private BigDecimal musicCostUsd;
        private BigDecimal imageCostUsd;
        private BigDecimal videoCostUsd;
        private Map<String, BigDecimal> providerCosts;
        private long totalCalls;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JobCostLedgerEntry {
        private UUID id;
        private String provider;
        private String stage;
        private String modelOrEndpoint;
        private Integer tokensOrUnits;
        private BigDecimal costUsd;
        private Instant createdAt;
    }

    // --- System Settings DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SystemSettingsResponse {
        private int shortsMaxSeconds;
        private String activeLlmModel;
        private String activeMusicProvider;
        private String activeImageProvider;
        private String activeVideoProvider;
        private BigDecimal budgetPerJobUsd;
        private BigDecimal budgetPerDayUsd;
        private int youtubeDailyQuotaLimit;
        private boolean antiDuplicationGuard;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSystemSettingsRequest {
        private Integer shortsMaxSeconds;
        private BigDecimal budgetPerJobUsd;
        private BigDecimal budgetPerDayUsd;
        private Boolean antiDuplicationGuard;
    }

    // --- Performance & Cost Analytics DTOs ---
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TenantCostSummaryResponse {
        private UUID tenantId;
        private String tenantName;
        private BigDecimal totalSpendUsd;
        private BigDecimal totalSpendUzs;
        private long totalCalls;
        private long totalJobs;
        private BigDecimal dailyBudgetUsd;
        private BigDecimal monthlyBudgetUsd;
        private boolean dailyBudgetExceeded;
        private boolean monthlyBudgetExceeded;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlanMarginResponse {
        private uz.kidstoon.common.enums.PlanCode planCode;
        private String planName;
        private long totalTenants;
        private BigDecimal subscriptionRevenueUsd;
        private BigDecimal providerSpendUsd;
        private BigDecimal grossMarginUsd;
        private double grossMarginPercentage;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CostOverrunAlertResponse {
        private UUID jobId;
        private UUID tenantId;
        private String topic;
        private Long creditsCharged;
        private BigDecimal creditsChargedValueUsd;
        private BigDecimal actualCostUsd;
        private BigDecimal overrunUsd;
        private Instant recordedAt;
    }
}
