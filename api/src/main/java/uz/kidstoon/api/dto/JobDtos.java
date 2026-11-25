package uz.kidstoon.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.VideoFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class JobDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateJobRequest {
        @NotBlank(message = "Topic is required")
        private String topic;

        private String language = "uz";

        @NotEmpty(message = "At least one video format is required")
        private List<VideoFormat> formats = List.of(VideoFormat.LANDSCAPE_16_9);

        private PublishMode publishMode = PublishMode.REQUIRE_APPROVAL;

        private List<UUID> targetChannelIds = new ArrayList<>();

        private UUID stylePresetId;

        private UUID seriesId;

        private List<UUID> characterIds = new ArrayList<>();

        @DecimalMin(value = "0.10", message = "Minimum budget is 0.10 USD")
        private BigDecimal budgetLimitUsd = new BigDecimal("5.0000");

        private boolean requiresScriptReview = false;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VideoJobResponse {
        private UUID id;
        private String topic;
        private String language;
        private JobStatus status;
        private StageType currentStage;
        private PublishMode publishMode;
        private List<String> requestedFormats;
        private BigDecimal costUsd;
        private BigDecimal budgetLimitUsd;
        private Long creditsReserved;
        private Long creditsCharged;
        private String moderationReason;
        private boolean scriptApproved;
        private int priority;
        private boolean requiresScriptReview;
        private String errorCode;
        private String errorMessage;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JobDetailResponse {
        private VideoJobResponse job;
        private String scriptJson;
        @Builder.Default
        private List<StageRunResponse> stages = new ArrayList<>();
        @Builder.Default
        private List<AssetResponse> assets = new ArrayList<>();
        @Builder.Default
        private List<DistributionTargetResponse> distributionTargets = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StageRunResponse {
        private UUID id;
        private StageType stage;
        private StageStatus status;
        private int attempt;
        private Long durationMs;
        private String errorMessage;
        private Instant startedAt;
        private Instant finishedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssetResponse {
        private UUID id;
        private AssetType type;
        private Integer sceneIndex;
        private VideoFormat format;
        private String language;
        private String mime;
        private Long sizeBytes;
        private String s3Key;
        private String presignedUrl;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DistributionTargetResponse {
        private UUID id;
        private UUID channelId;
        private String channelTitle;
        private VideoFormat format;
        private String language;
        private String title;
        private String description;
        private String privacyStatus;
        private Instant publishAt;
        private DistributionStatus status;
        private String youtubeVideoId;
        private Long bytesUploaded;
        private String lastError;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JobApprovalRequest {
        private boolean approved = true;
        private String rejectionReason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateScriptRequest {
        @NotBlank(message = "Script JSON payload is required")
        private String scriptJson;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegenerateSceneRequest {
        private String promptEn;
        private boolean regenerateImage = true;
        private boolean regenerateVideo = false;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegenerateSceneResponse {
        private UUID jobId;
        private int sceneIndex;
        private String imageS3Key;
        private String videoS3Key;
        private String presignedImageUrl;
        private String presignedVideoUrl;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DownloadVideoResponse {
        private UUID jobId;
        private UUID assetId;
        private String s3Key;
        private String downloadUrl;
        private Long expiresInSeconds;
    }
}
