package uz.kidstoon.youtube.error;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

@Slf4j
@Component
@RequiredArgsConstructor
public class YouTubeErrorClassifier {

    private final ObjectMapper objectMapper;

    /**
     * Classifies HTTP status code and response body into a strongly-typed KidsToonException.
     */
    public KidsToonException classifyError(int statusCode, String responseBody) {
        String reason = "";
        String message = responseBody;

        try {
            if (responseBody != null && !responseBody.isBlank()) {
                JsonNode root = objectMapper.readTree(responseBody);
                JsonNode errorNode = root.path("error");
                if (!errorNode.isMissingNode()) {
                    message = errorNode.path("message").asText(responseBody);
                    JsonNode errorsArray = errorNode.path("errors");
                    if (errorsArray.isArray() && !errorsArray.isEmpty()) {
                        reason = errorsArray.get(0).path("reason").asText("");
                    }
                    if (reason.isBlank()) {
                        reason = errorNode.path("status").asText("");
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Could not parse YouTube error response JSON: {}", e.getMessage());
        }

        return mapToException(statusCode, reason, message);
    }

    /**
     * Classifies GoogleJsonResponseException from Google API Client.
     */
    public KidsToonException classifyException(GoogleJsonResponseException e) {
        int statusCode = e.getStatusCode();
        String reason = "";
        String message = e.getMessage();

        if (e.getDetails() != null) {
            message = e.getDetails().getMessage();
            if (e.getDetails().getErrors() != null && !e.getDetails().getErrors().isEmpty()) {
                reason = e.getDetails().getErrors().get(0).getReason();
            }
        }

        return mapToException(statusCode, reason, message);
    }

    private KidsToonException mapToException(int statusCode, String reason, String message) {
        log.warn("Classifying YouTube error: status={}, reason={}, message={}", statusCode, reason, message);

        if (statusCode == 401 || "invalid_grant".equalsIgnoreCase(reason) || "authError".equalsIgnoreCase(reason)) {
            return new KidsToonException(ErrorCode.YT_INVALID_GRANT, message);
        }

        if (statusCode == 403) {
            if ("quotaExceeded".equalsIgnoreCase(reason)) {
                return new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED, message);
            }
            if ("userRateLimitExceeded".equalsIgnoreCase(reason) || "rateLimitExceeded".equalsIgnoreCase(reason)) {
                return new KidsToonException(ErrorCode.YT_RATE_LIMIT_EXCEEDED, message);
            }
            if ("uploadLimitExceeded".equalsIgnoreCase(reason)) {
                return new KidsToonException(ErrorCode.YT_UPLOAD_LIMIT_EXCEEDED, message);
            }
            if ("commentsDisabled".equalsIgnoreCase(reason)) {
                return new KidsToonException(ErrorCode.YT_COMMENTS_DISABLED, message);
            }
            if ("insufficientPermissions".equalsIgnoreCase(reason) || "forbidden".equalsIgnoreCase(reason)) {
                if (message != null && message.toLowerCase().contains("thumbnail")) {
                    return new KidsToonException(ErrorCode.YT_THUMBNAIL_NOT_ALLOWED, message);
                }
                return new KidsToonException(ErrorCode.YT_INSUFFICIENT_PERMISSIONS, message);
            }
            return new KidsToonException(ErrorCode.YT_FORBIDDEN, message);
        }

        if (statusCode == 404) {
            if (message != null && message.toLowerCase().contains("playlist")) {
                return new KidsToonException(ErrorCode.YT_PLAYLIST_NOT_FOUND, message);
            }
            return new KidsToonException(ErrorCode.YT_VIDEO_NOT_FOUND, message);
        }

        if (statusCode == 400) {
            if (message != null && (message.toLowerCase().contains("thumbnail") || message.toLowerCase().contains("image"))) {
                return new KidsToonException(ErrorCode.YT_THUMBNAIL_TOO_LARGE, message);
            }
            return new KidsToonException(ErrorCode.YT_INVALID_METADATA, message);
        }

        if (statusCode == 409) {
            return new KidsToonException(ErrorCode.DUPLICATE_DISTRIBUTION_DETECTED, message);
        }

        if (statusCode >= 500) {
            return new KidsToonException(ErrorCode.INTERNAL_SERVER_ERROR, "YouTube backend error (HTTP " + statusCode + "): " + message);
        }

        return new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "YouTube API error (HTTP " + statusCode + "): " + message);
    }
}
