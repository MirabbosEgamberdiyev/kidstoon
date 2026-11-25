package uz.kidstoon.youtube.upload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class ResumableUploader {

    private final YouTubeProperties properties;
    private final QuotaManager quotaManager;
    private final GoogleOAuthService oAuthService;
    private final StorageService storageService;
    private final DistributionTargetRepository targetRepository;
    private final YouTubeErrorClassifier errorClassifier;
    private final ObjectMapper objectMapper;
    private final WebClient webClient;

    private static final String RESUMABLE_UPLOAD_INIT_URL =
            "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status";

    private record UploadResult(int statusCode, String body, List<String> locations, List<String> ranges) {}

    @Autowired
    public ResumableUploader(
            YouTubeProperties properties,
            QuotaManager quotaManager,
            GoogleOAuthService oAuthService,
            StorageService storageService,
            DistributionTargetRepository targetRepository,
            YouTubeErrorClassifier errorClassifier,
            ObjectMapper objectMapper,
            WebClient.Builder webClientBuilder
    ) {
        this.properties = properties;
        this.quotaManager = quotaManager;
        this.oAuthService = oAuthService;
        this.storageService = storageService;
        this.targetRepository = targetRepository;
        this.errorClassifier = errorClassifier;
        this.objectMapper = objectMapper;
        HttpClient httpClient = HttpClient.create()
                .responseTimeout(Duration.ofSeconds(120));
        this.webClient = (webClientBuilder != null ? webClientBuilder : WebClient.builder())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    public ResumableUploader(
            YouTubeProperties properties,
            QuotaManager quotaManager,
            GoogleOAuthService oAuthService,
            StorageService storageService,
            DistributionTargetRepository targetRepository,
            YouTubeErrorClassifier errorClassifier,
            ObjectMapper objectMapper
    ) {
        this(properties, quotaManager, oAuthService, storageService, targetRepository,
                errorClassifier, objectMapper, WebClient.builder());
    }

    /**
     * Executes resumable upload in 8 MB chunks streamed from disk with automatic network recovery.
     */
    public String uploadVideo(DistributionTarget target, String videoS3Key) {
        // Idempotency: If already uploaded, return video ID
        if (target.getYoutubeVideoId() != null && !target.getYoutubeVideoId().isBlank()) {
            log.info("Idempotent check: Target {} already uploaded with YouTube Video ID: {}",
                    target.getId(), target.getYoutubeVideoId());
            return target.getYoutubeVideoId();
        }

        validateTargetMetadata(target);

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

        boolean uploadSucceeded = false;
        Path tempVideoFile = null;
        try {
            String accessToken = oAuthService.getFreshAccessToken(target.getChannel().getAccount());

            // 1. Initialize resumable upload session if not already created
            String sessionUri = target.getUploadSessionUri();
            if (sessionUri == null || sessionUri.isBlank()) {
                sessionUri = initUploadSession(target, accessToken);
                target.setUploadSessionUri(sessionUri);
                target.setStatus(DistributionStatus.UPLOADING);
                targetRepository.save(target);
            }

            // 2. Stage video to local temp file and stream chunks without holding whole file in heap
            tempVideoFile = Files.createTempFile("kidstoon_yt_upload_", ".mp4");
            storageService.downloadToFile(videoS3Key, tempVideoFile);
            if (!Files.exists(tempVideoFile) || Files.size(tempVideoFile) == 0) {
                byte[] fallbackBytes = storageService.downloadBytes(videoS3Key);
                if (fallbackBytes != null && fallbackBytes.length > 0) {
                    Files.write(tempVideoFile, fallbackBytes);
                }
            }
            long totalBytes = Files.size(tempVideoFile);
            if (totalBytes <= 0) {
                throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Downloaded video file is empty: " + videoS3Key);
            }
            int chunkSize = Math.max(256 * 1024, properties.getUploadChunkSizeMb() * 1024 * 1024); // 8 MB default

            // Check if resuming from previous byte offset
            long startByte = getResumableOffset(sessionUri, totalBytes);
            log.info("Starting/resuming video upload from byte {}/{} for target {}", startByte, totalBytes, target.getId());

            String youtubeVideoId = null;

            try (FileChannel channel = FileChannel.open(tempVideoFile, StandardOpenOption.READ)) {
                while (startByte < totalBytes) {
                    long endByte = Math.min(startByte + chunkSize - 1, totalBytes - 1);
                    int currentChunkLength = (int) (endByte - startByte + 1);
                    byte[] chunk = readChunk(channel, startByte, currentChunkLength);

                    String contentRange = String.format("bytes %d-%d/%d", startByte, endByte, totalBytes);
                    log.debug("Uploading chunk: {}", contentRange);

                    UploadResult result = webClient.put()
                            .uri(sessionUri)
                            .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(currentChunkLength))
                            .header("Content-Range", contentRange)
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .bodyValue(chunk)
                            .exchangeToMono(resp -> {
                                int code = resp.statusCode().value();
                                List<String> locs = resp.headers().header(HttpHeaders.LOCATION);
                                List<String> ranges = resp.headers().header("Range");
                                if (code == 308) {
                                    return resp.releaseBody().thenReturn(new UploadResult(code, null, locs, ranges));
                                }
                                return resp.bodyToMono(String.class)
                                        .defaultIfEmpty("")
                                        .map(body -> new UploadResult(code, body, locs, ranges));
                            })
                            .block(Duration.ofSeconds(120));

                    if (result == null) {
                        throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT, "Empty response from YouTube upload endpoint");
                    }

                    if (result.statusCode() == 308) {
                        startByte = endByte + 1;
                        target.setBytesUploaded(startByte);
                        targetRepository.save(target);
                    } else if (result.statusCode() >= 200 && result.statusCode() < 300) {
                        JsonNode videoNode = objectMapper.readTree(result.body());
                        youtubeVideoId = videoNode.path("id").asText();
                        break;
                    } else {
                        log.error("Upload chunk error (HTTP {}): {}", result.statusCode(), result.body());
                        throw errorClassifier.classifyError(result.statusCode(), result.body());
                    }
                }
            }

            if (youtubeVideoId != null && !youtubeVideoId.isBlank()) {
                target.setYoutubeVideoId(youtubeVideoId);
                target.setBytesUploaded(totalBytes);
                target.setStatus(DistributionStatus.UPLOADED);
                targetRepository.save(target);
                uploadSucceeded = true;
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
        } finally {
            if (!uploadSucceeded) {
                quotaManager.releaseQuota(gcpProjectId, "videos.insert");
            }
            if (tempVideoFile != null) {
                try {
                    Files.deleteIfExists(tempVideoFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void validateTargetMetadata(DistributionTarget target) {
        String title = target.getTitle();
        if (title == null || title.isBlank() || title.length() > 100) {
            throw new KidsToonException(ErrorCode.YT_INVALID_METADATA, "YouTube title must be 1..100 characters");
        }
        String description = target.getDescription();
        if (description != null && description.length() > 5000) {
            throw new KidsToonException(ErrorCode.YT_INVALID_METADATA, "YouTube description exceeds 5000 characters");
        }
        if (target.getTags() != null && !target.getTags().isEmpty()) {
            int totalTagChars = String.join(",", target.getTags()).length();
            if (totalTagChars > 500) {
                throw new KidsToonException(ErrorCode.YT_INVALID_METADATA, "YouTube tags exceed 500 characters total");
            }
        }
        if (!target.isMadeForKids()) {
            throw new KidsToonException(ErrorCode.YT_INVALID_METADATA, "COPPA compliance requires madeForKids=true");
        }
    }

    private byte[] readChunk(FileChannel channel, long offset, int length) throws IOException {
        byte[] chunk = new byte[length];
        ByteBuffer buffer = ByteBuffer.wrap(chunk);
        channel.position(offset);
        while (buffer.hasRemaining()) {
            int read = channel.read(buffer);
            if (read == -1) {
                break;
            }
        }
        return chunk;
    }

    private String initUploadSession(DistributionTarget target, String accessToken) throws Exception {
        log.info("Initiating resumable upload session for target: {}", target.getId());

        Map<String, Object> snippet = Map.of(
                "title", target.getTitle(),
                "description", target.getDescription() != null ? target.getDescription() : "",
                "tags", target.getTags() != null ? target.getTags() : List.of(),
                "categoryId", target.getCategoryId() != null ? target.getCategoryId() : "1",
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

        UploadResult response = webClient.post()
                .uri(RESUMABLE_UPLOAD_INIT_URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .exchangeToMono(resp -> {
                    int code = resp.statusCode().value();
                    List<String> locs = resp.headers().header(HttpHeaders.LOCATION);
                    if (resp.statusCode().is2xxSuccessful()) {
                        return resp.releaseBody().thenReturn(new UploadResult(code, null, locs, List.of()));
                    }
                    return resp.bodyToMono(String.class)
                            .defaultIfEmpty("")
                            .map(body -> new UploadResult(code, body, locs, List.of()));
                })
                .block(Duration.ofSeconds(30));

        if (response == null) {
            throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT, "Empty response initiating YouTube upload session");
        }

        if (response.statusCode() >= 200 && response.statusCode() < 300 && !response.locations().isEmpty()) {
            return response.locations().get(0);
        }

        throw errorClassifier.classifyError(response.statusCode(), response.body());
    }

    private long getResumableOffset(String sessionUri, long totalBytes) {
        try {
            UploadResult response = webClient.put()
                    .uri(sessionUri)
                    .header("Content-Range", "bytes */" + totalBytes)
                    .exchangeToMono(resp -> {
                        int code = resp.statusCode().value();
                        List<String> ranges = resp.headers().header("Range");
                        return resp.releaseBody()
                                .onErrorResume(ex -> Mono.empty())
                                .thenReturn(new UploadResult(code, null, List.of(), ranges));
                    })
                    .block(Duration.ofSeconds(15));

            if (response != null && response.statusCode() == 308 && !response.ranges().isEmpty()) {
                String range = response.ranges().get(0); // e.g. "bytes=0-8388607"
                String[] parts = range.split("-");
                if (parts.length > 1) {
                    return Long.parseLong(parts[1]) + 1;
                }
            }
        } catch (Exception e) {
            log.warn("Could not determine resume offset, starting from 0: {}", e.getMessage());
        }
        return 0L;
    }
}
