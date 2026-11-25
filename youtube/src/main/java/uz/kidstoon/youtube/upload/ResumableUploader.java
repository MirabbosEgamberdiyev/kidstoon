package uz.kidstoon.youtube.upload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.common.util.TimeUtils;
import uz.kidstoon.youtube.config.YouTubeProperties;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResumableUploader {

    private final YouTubeProperties properties;
    private final QuotaManager quotaManager;
    private final GoogleOAuthService oAuthService;
    private final StorageService storageService;
    private final DistributionTargetRepository targetRepository;
    private final YouTubeErrorClassifier errorClassifier;
    private final ObjectMapper objectMapper;

    private static final String RESUMABLE_UPLOAD_INIT_URL =
            "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status";

    /**
     * Executes resumable upload in 8 MB chunks with automatic network recovery.
     */
    public String uploadVideo(DistributionTarget target, String videoS3Key) {
        // Idempotency: If already uploaded, return video ID
        if (target.getYoutubeVideoId() != null && !target.getYoutubeVideoId().isBlank()) {
            log.info("Idempotent check: Target {} already uploaded with YouTube Video ID: {}",
                    target.getId(), target.getYoutubeVideoId());
            return target.getYoutubeVideoId();
        }

        // Tenant daily limit check (Pacific reset)
        if (target.getTenant() != null && target.getTenant().getDailyYoutubeUploadsLimit() > 0) {
            Instant pacificMidnight = TimeUtils.getPacificToday().atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
            long uploadsToday = targetRepository.countTenantUploadsSince(target.getTenant().getId(), pacificMidnight);
            if (uploadsToday >= target.getTenant().getDailyYoutubeUploadsLimit()) {
                log.warn("Tenant {} daily YouTube upload limit exceeded ({}/{}). Queuing target {}",
                        target.getTenant().getId(), uploadsToday, target.getTenant().getDailyYoutubeUploadsLimit(), target.getId());
                target.setStatus(DistributionStatus.QUEUED);
                targetRepository.save(target);
                throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED, "Daily YouTube upload limit reached for tenant plan");
            }
        }

        String gcpProjectId = target.getChannel().getAccount().getGcpProjectId();

        // Reserve 1,600 quota units for videos.insert
        boolean quotaGranted = quotaManager.reserveQuota(gcpProjectId, "videos.insert");
        if (!quotaGranted) {
            log.warn("Quota exceeded for videos.insert. Queuing target {}", target.getId());
            target.setStatus(DistributionStatus.QUEUED);
            targetRepository.save(target);
            throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED);
        }

        String accessToken = oAuthService.getFreshAccessToken(target.getChannel().getAccount());

        try {
            // 1. Initialize resumable upload session if not already created
            String sessionUri = target.getUploadSessionUri();
            if (sessionUri == null || sessionUri.isBlank()) {
                sessionUri = initUploadSession(target, accessToken);
                target.setUploadSessionUri(sessionUri);
                target.setStatus(DistributionStatus.UPLOADING);
                targetRepository.save(target);
            }

            // 2. Stream and upload in 8 MB chunks
            byte[] videoBytes = storageService.downloadBytes(videoS3Key);
            long totalBytes = videoBytes.length;
            int chunkSize = properties.getUploadChunkSizeMb() * 1024 * 1024; // 8 MB

            // Check if resuming from previous byte offset
            long startByte = getResumableOffset(sessionUri, totalBytes);
            log.info("Starting/resuming video upload from byte {}/{} for target {}", startByte, totalBytes, target.getId());

            String youtubeVideoId = null;

            while (startByte < totalBytes) {
                long endByte = Math.min(startByte + chunkSize - 1, totalBytes - 1);
                int currentChunkLength = (int) (endByte - startByte + 1);
                byte[] chunk = Arrays.copyOfRange(videoBytes, (int) startByte, (int) (endByte + 1));

                String contentRange = String.format("bytes %d-%d/%d", startByte, endByte, totalBytes);
                log.debug("Uploading chunk: {}", contentRange);

                ClientResponse response = WebClient.create().put()
                        .uri(sessionUri)
                        .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(currentChunkLength))
                        .header("Content-Range", contentRange)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .bodyValue(chunk)
                        .exchange()
                        .block();

                HttpStatus status = (HttpStatus) response.statusCode();

                if (status.value() == 308) {
                    // Resume Incomplete: advance startByte
                    startByte = endByte + 1;
                    target.setBytesUploaded(startByte);
                    targetRepository.save(target);
                } else if (status.is2xxSuccessful()) {
                    // Upload Complete!
                    String responseBody = response.bodyToMono(String.class).block();
                    JsonNode videoNode = objectMapper.readTree(responseBody);
                    youtubeVideoId = videoNode.path("id").asText();
                    break;
                } else {
                    String errorBody = response.bodyToMono(String.class).block();
                    log.error("Upload chunk error (HTTP {}): {}", status.value(), errorBody);
                    throw errorClassifier.classifyError(status.value(), errorBody);
                }
            }

            if (youtubeVideoId != null && !youtubeVideoId.isBlank()) {
                target.setYoutubeVideoId(youtubeVideoId);
                target.setBytesUploaded(totalBytes);
                target.setStatus(DistributionStatus.UPLOADED);
                targetRepository.save(target);
                log.info("Video successfully uploaded! YouTube Video ID: {}", youtubeVideoId);
                return youtubeVideoId;
            }

            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to retrieve YouTube Video ID after upload");

        } catch (KidsToonException e) {
            target.setLastError(e.getMessage());
            targetRepository.save(target);
            throw e;
        } catch (Exception e) {
            log.error("Resumable upload failed for target {}", target.getId(), e);
            target.setLastError(e.getMessage());
            targetRepository.save(target);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Upload failed: " + e.getMessage(), e);
        }
    }

    private String initUploadSession(DistributionTarget target, String accessToken) throws Exception {
        log.info("Initiating resumable upload session for target: {}", target.getId());

        Map<String, Object> snippet = Map.of(
                "title", target.getTitle(),
                "description", target.getDescription(),
                "tags", target.getTags(),
                "categoryId", target.getCategoryId(),
                "defaultLanguage", target.getLanguage(),
                "defaultAudioLanguage", target.getLanguage()
        );

        Map<String, Object> status = new java.util.HashMap<>(Map.of(
                "privacyStatus", target.getPrivacyStatus(),
                "selfDeclaredMadeForKids", target.isMadeForKids(),
                "containsSyntheticMedia", target.isContainsSyntheticMedia(),
                "embeddable", true,
                "license", "youtube"
        ));

        // If scheduled publish date is present and status is private
        if (target.getPublishAt() != null && "private".equalsIgnoreCase(target.getPrivacyStatus())) {
            status.put("publishAt", target.getPublishAt().toString());
        }

        Map<String, Object> requestBody = Map.of(
                "snippet", snippet,
                "status", status
        );

        ClientResponse response = WebClient.create().post()
                .uri(RESUMABLE_UPLOAD_INIT_URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .exchange()
                .block();

        if (response.statusCode().is2xxSuccessful()) {
            List<String> locationHeaders = response.headers().header(HttpHeaders.LOCATION);
            if (!locationHeaders.isEmpty()) {
                return locationHeaders.get(0);
            }
        }

        String error = response.bodyToMono(String.class).block();
        throw errorClassifier.classifyError(response.statusCode().value(), error);
    }

    private long getResumableOffset(String sessionUri, long totalBytes) {
        try {
            ClientResponse response = WebClient.create().put()
                    .uri(sessionUri)
                    .header("Content-Range", "bytes */" + totalBytes)
                    .exchange()
                    .block();

            if (response.statusCode().value() == 308) {
                List<String> rangeHeaders = response.headers().header("Range");
                if (!rangeHeaders.isEmpty()) {
                    String range = rangeHeaders.get(0); // e.g. "bytes=0-8388607"
                    String[] parts = range.split("-");
                    if (parts.length > 1) {
                        return Long.parseLong(parts[1]) + 1;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Could not determine resume offset, starting from 0: {}", e.getMessage());
        }
        return 0L;
    }
}
