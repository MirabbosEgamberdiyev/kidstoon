package uz.kidstoon.youtube.upload;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.InputStreamContent;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.Caption;
import com.google.api.services.youtube.model.CaptionSnippet;
import com.google.api.services.youtube.model.PlaylistItem;
import com.google.api.services.youtube.model.PlaylistItemSnippet;
import com.google.api.services.youtube.model.ResourceId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.client.YouTubeServiceFactory;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class PostUploadProcessor {

    private final YouTubeServiceFactory serviceFactory;
    private final GoogleOAuthService oAuthService;
    private final QuotaManager quotaManager;
    private final StorageService storageService;
    private final AssetRepository assetRepository;
    private final YouTubeChannelRepository channelRepository;
    private final YouTubeErrorClassifier errorClassifier;

    private static final long MAX_THUMBNAIL_BYTES = 2L * 1024 * 1024; // 2 MB limit

    /**
     * Executes all post-upload steps: custom thumbnail, SRT captions, and playlist assignment.
     */
    public void processPostUpload(DistributionTarget target, String youtubeVideoId) {
        log.info("Starting post-upload processing for video {} on channel {}",
                youtubeVideoId, target.getChannel().getChannelId());

        String accessToken = oAuthService.getFreshAccessToken(target.getChannel().getAccount());
        YouTube youtube = serviceFactory.createYouTubeClient(accessToken);
        String gcpProjectId = target.getChannel().getAccount().getGcpProjectId();

        // 1. Set Custom Thumbnail
        uploadThumbnail(target, youtube, youtubeVideoId, gcpProjectId);

        // 2. Insert Captions / Subtitles
        uploadCaptions(target, youtube, youtubeVideoId, gcpProjectId);

        // 3. Add to Playlists
        addToPlaylists(target, youtube, youtubeVideoId, gcpProjectId);

        log.info("Post-upload processing completed successfully for video {}", youtubeVideoId);
    }

    private void uploadThumbnail(DistributionTarget target, YouTube youtube, String videoId, String gcpProjectId) {
        Optional<Asset> thumbnailAsset = assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(
                target.getJob().getId(), AssetType.THUMBNAIL, target.getFormat(), target.getLanguage()
        ).or(() -> assetRepository.findByJobIdAndType(target.getJob().getId(), AssetType.THUMBNAIL).stream().findFirst());

        if (thumbnailAsset.isEmpty()) {
            log.info("No custom thumbnail asset found for job {}", target.getJob().getId());
            return;
        }

        Asset asset = thumbnailAsset.get();
        if (asset.getSizeBytes() != null && asset.getSizeBytes() > MAX_THUMBNAIL_BYTES) {
            log.warn("Thumbnail for job {} exceeds 2 MB limit ({} bytes)", target.getJob().getId(), asset.getSizeBytes());
            throw new KidsToonException(ErrorCode.YT_THUMBNAIL_TOO_LARGE, "Thumbnail image exceeds 2 MB");
        }

        if (!quotaManager.reserveQuota(gcpProjectId, "thumbnails.set")) {
            log.warn("Quota exceeded for thumbnails.set on project {}. Skipping thumbnail.", gcpProjectId);
            return;
        }

        try {
            byte[] imageBytes = storageService.downloadBytes(asset.getS3Key());
            if (imageBytes.length > MAX_THUMBNAIL_BYTES) {
                throw new KidsToonException(ErrorCode.YT_THUMBNAIL_TOO_LARGE, "Thumbnail image exceeds 2 MB");
            }

            InputStreamContent mediaContent = new InputStreamContent("image/jpeg", new ByteArrayInputStream(imageBytes));
            mediaContent.setLength(imageBytes.length);

            youtube.thumbnails().set(videoId, mediaContent).execute();
            log.info("Custom thumbnail uploaded successfully for video {}", videoId);

        } catch (GoogleJsonResponseException e) {
            KidsToonException ex = errorClassifier.classifyException(e);
            if (ex.getErrorCode() == ErrorCode.YT_THUMBNAIL_NOT_ALLOWED) {
                log.warn("Channel {} is not verified for custom thumbnails. Marking channel unverified.", target.getChannel().getChannelId());
                YouTubeChannel channel = target.getChannel();
                channel.setVerifiedForCustomThumbnails(false);
                channelRepository.save(channel);
            } else {
                log.error("Failed to upload custom thumbnail for video {}: {}", videoId, e.getMessage());
            }
        } catch (Exception e) {
            log.error("Unexpected error setting thumbnail for video {}: {}", videoId, e.getMessage(), e);
        }
    }

    private void uploadCaptions(DistributionTarget target, YouTube youtube, String videoId, String gcpProjectId) {
        Optional<Asset> subtitleAsset = assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(
                target.getJob().getId(), AssetType.SUBTITLE, target.getFormat(), target.getLanguage()
        ).or(() -> assetRepository.findByJobIdAndType(target.getJob().getId(), AssetType.SUBTITLE).stream().findFirst());

        if (subtitleAsset.isEmpty()) {
            log.debug("No subtitle asset found for job {}", target.getJob().getId());
            return;
        }

        if (!quotaManager.reserveQuota(gcpProjectId, "captions.insert")) {
            log.warn("Quota exceeded for captions.insert on project {}. Skipping captions.", gcpProjectId);
            return;
        }

        try {
            byte[] subBytes = storageService.downloadBytes(subtitleAsset.get().getS3Key());
            InputStreamContent mediaContent = new InputStreamContent("text/plain", new ByteArrayInputStream(subBytes));
            mediaContent.setLength(subBytes.length);

            Caption caption = new Caption();
            CaptionSnippet snippet = new CaptionSnippet();
            snippet.setVideoId(videoId);
            snippet.setLanguage(target.getLanguage());
            snippet.setName(target.getLanguage().toUpperCase() + " Subtitles");
            snippet.setIsDraft(false);
            caption.setSnippet(snippet);

            youtube.captions().insert(Collections.singletonList("snippet"), caption, mediaContent)
                    .setSync(true)
                    .execute();

            log.info("Captions successfully uploaded for video {} (lang: {})", videoId, target.getLanguage());

        } catch (GoogleJsonResponseException e) {
            log.error("Google API error inserting captions for video {}: {}", videoId, e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error inserting captions for video {}: {}", videoId, e.getMessage(), e);
        }
    }

    private void addToPlaylists(DistributionTarget target, YouTube youtube, String videoId, String gcpProjectId) {
        List<String> playlistIds = target.getPlaylistIds();
        if (playlistIds == null || playlistIds.isEmpty()) {
            return;
        }

        for (String playlistId : playlistIds) {
            if (playlistId == null || playlistId.isBlank()) {
                continue;
            }

            if (!quotaManager.reserveQuota(gcpProjectId, "playlistItems.insert")) {
                log.warn("Quota exceeded for playlistItems.insert. Skipping playlist {}", playlistId);
                continue;
            }

            try {
                PlaylistItem item = new PlaylistItem();
                PlaylistItemSnippet snippet = new PlaylistItemSnippet();
                snippet.setPlaylistId(playlistId);
                snippet.setResourceId(new ResourceId().setKind("youtube#video").setVideoId(videoId));
                item.setSnippet(snippet);

                youtube.playlistItems().insert(Collections.singletonList("snippet"), item).execute();
                log.info("Video {} added to playlist {}", videoId, playlistId);

            } catch (GoogleJsonResponseException e) {
                KidsToonException ex = errorClassifier.classifyException(e);
                log.warn("Failed to add video {} to playlist {}: {}", videoId, playlistId, ex.getMessage());
            } catch (Exception e) {
                log.error("Error adding video {} to playlist {}: {}", videoId, playlistId, e.getMessage(), e);
            }
        }
    }
}
