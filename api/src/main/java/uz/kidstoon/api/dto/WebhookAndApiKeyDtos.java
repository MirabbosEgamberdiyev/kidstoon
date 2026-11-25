package uz.kidstoon.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

public class WebhookAndApiKeyDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateApiKeyRequest {
        private String name;
        private String scopes; // e.g. jobs:read,jobs:write
        private Instant expiresAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ApiKeyCreatedResponse {
        private UUID id;
        private String name;
        private String rawKey; // Presented only once!
        private String keyPrefix;
        private String scopes;
        private Instant expiresAt;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ApiKeyResponse {
        private UUID id;
        private String name;
        private String keyPrefix;
        private String scopes;
        private boolean revoked;
        private Instant lastUsedAt;
        private Instant expiresAt;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateWebhookRequest {
        private String url;
        private String events; // comma-separated e.g. job.completed,video.published
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WebhookResponse {
        private UUID id;
        private String url;
        private String secret;
        private String events;
        private boolean active;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WebhookDeliveryResponse {
        private UUID id;
        private UUID subscriptionId;
        private String eventType;
        private Integer statusCode;
        private int attemptNumber;
        private boolean success;
        private Instant createdAt;
    }
}
