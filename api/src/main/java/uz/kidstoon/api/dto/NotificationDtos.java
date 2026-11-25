package uz.kidstoon.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class NotificationDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationItemResponse {
        private UUID id;
        private String title;
        private String message;
        private String type; // INFO, WARNING, SUCCESS, ERROR
        private boolean read;
        private String metadataJson;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationListResponse {
        private List<NotificationItemResponse> items;
        private long totalElements;
        private int totalPages;
        private int currentPage;
        private long unreadCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationPreferenceDto {
        private String channel; // IN_APP, EMAIL, TELEGRAM
        private String eventType; // JOB_COMPLETED, JOB_FAILED, APPROVAL_NEEDED, LOW_CREDITS, CHANNEL_RECONNECT, SECURITY_ALERT
        private boolean enabled;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateNotificationPreferencesRequest {
        private List<NotificationPreferenceDto> preferences;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TelegramPairingResponse {
        private String token;
        private String deepLinkUrl;
        private Instant expiresAt;
    }
}
