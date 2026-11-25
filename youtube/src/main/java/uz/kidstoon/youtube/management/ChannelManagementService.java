package uz.kidstoon.youtube.management;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.PlaylistSnippet;
import com.google.api.services.youtube.model.PlaylistStatus;
import com.google.api.services.youtube.model.Video;
import com.google.api.services.youtube.model.VideoListResponse;
import com.google.api.services.youtube.model.VideoSnippet;
import com.google.api.services.youtube.model.VideoStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.Playlist;
import uz.kidstoon.domain.entity.Series;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.PlaylistRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.client.YouTubeServiceFactory;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChannelManagementService {

    private final YouTubeChannelRepository channelRepository;
    private final DistributionTargetRepository targetRepository;
    private final PlaylistRepository playlistRepository;
    private final SeriesRepository seriesRepository;
    private final GoogleOAuthService oAuthService;
    private final YouTubeServiceFactory serviceFactory;
    private final QuotaManager quotaManager;
    private final YouTubeErrorClassifier errorClassifier;

    @Transactional
    public void updateVideoMetadata(UUID targetId, String title, String description,
                                    List<String> tags, String categoryId, String privacyStatus) {
        DistributionTarget target = targetRepository.findById(targetId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Target not found"));

        String videoId = target.getYoutubeVideoId();
        if (videoId == null || videoId.isBlank()) {
            throw new KidsToonException(ErrorCode.YT_VIDEO_NOT_FOUND, "Target does not have a YouTube Video ID");
        }

        YouTubeChannel channel = target.getChannel();
        String gcpProjectId = channel.getAccount().getGcpProjectId();

        if (!quotaManager.reserveQuota(gcpProjectId, "videos.update")) {
            throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED);
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            VideoListResponse listResponse = youtube.videos()
                    .list(List.of("snippet", "status"))
                    .setId(Collections.singletonList(videoId))
                    .execute();

            if (listResponse.getItems() == null || listResponse.getItems().isEmpty()) {
                throw new KidsToonException(ErrorCode.YT_VIDEO_NOT_FOUND, "Video not found on YouTube");
            }

            Video video = listResponse.getItems().get(0);
            VideoSnippet snippet = video.getSnippet();
            if (title != null && !title.isBlank()) {
                snippet.setTitle(title);
                target.setTitle(title);
            }
            if (description != null) {
                snippet.setDescription(description);
                target.setDescription(description);
            }
            if (tags != null && !tags.isEmpty()) {
                snippet.setTags(tags);
                target.setTags(tags);
            }
            if (categoryId != null && !categoryId.isBlank()) {
                snippet.setCategoryId(categoryId);
                target.setCategoryId(categoryId);
            }

            VideoStatus status = video.getStatus();
            if (privacyStatus != null && !privacyStatus.isBlank()) {
                status.setPrivacyStatus(privacyStatus);
                target.setPrivacyStatus(privacyStatus);
            }
            // Strict Made-For-Kids compliance
            status.setSelfDeclaredMadeForKids(true);

            youtube.videos().update(List.of("snippet", "status"), video).execute();
            targetRepository.save(target);

            log.info("Successfully updated YouTube video metadata: {}", videoId);

        } catch (GoogleJsonResponseException e) {
            throw errorClassifier.classifyException(e);
        } catch (KidsToonException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to update video metadata for video {}", videoId, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to update video: " + e.getMessage(), e);
        }
    }

    @Transactional
    public void deleteVideo(UUID targetId) {
        DistributionTarget target = targetRepository.findById(targetId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Target not found"));

        String videoId = target.getYoutubeVideoId();
        if (videoId == null || videoId.isBlank()) {
            return;
        }

        YouTubeChannel channel = target.getChannel();
        String gcpProjectId = channel.getAccount().getGcpProjectId();

        if (!quotaManager.reserveQuota(gcpProjectId, "videos.delete")) {
            throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED);
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            youtube.videos().delete(videoId).execute();
            target.setYoutubeVideoId(null);
            targetRepository.save(target);

            log.info("Deleted video {} from YouTube", videoId);

        } catch (GoogleJsonResponseException e) {
            throw errorClassifier.classifyException(e);
        } catch (Exception e) {
            log.error("Failed to delete video {}", videoId, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to delete video: " + e.getMessage(), e);
        }
    }

    @Transactional
    public Playlist createPlaylist(UUID channelId, String title, String description,
                                   String privacyStatus, UUID seriesId) {
        YouTubeChannel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found"));

        String gcpProjectId = channel.getAccount().getGcpProjectId();
        if (!quotaManager.reserveQuota(gcpProjectId, "playlists.insert")) {
            throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED);
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            com.google.api.services.youtube.model.Playlist ytPlaylist = new com.google.api.services.youtube.model.Playlist();
            PlaylistSnippet snippet = new PlaylistSnippet();
            snippet.setTitle(title);
            snippet.setDescription(description != null ? description : "");
            snippet.setDefaultLanguage(channel.getDefaultLanguage());
            ytPlaylist.setSnippet(snippet);

            PlaylistStatus status = new PlaylistStatus();
            status.setPrivacyStatus(privacyStatus != null ? privacyStatus : "public");
            ytPlaylist.setStatus(status);

            com.google.api.services.youtube.model.Playlist created = youtube.playlists()
                    .insert(List.of("snippet", "status"), ytPlaylist)
                    .execute();

            Series series = null;
            if (seriesId != null) {
                series = seriesRepository.findById(seriesId).orElse(null);
            }

            Playlist playlist = Playlist.builder()
                    .channel(channel)
                    .youtubePlaylistId(created.getId())
                    .title(title)
                    .series(series)
                    .build();

            log.info("Created YouTube playlist: {} ({})", title, created.getId());
            return playlistRepository.save(playlist);

        } catch (GoogleJsonResponseException e) {
            throw errorClassifier.classifyException(e);
        } catch (Exception e) {
            log.error("Failed to create playlist", e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to create playlist: " + e.getMessage(), e);
        }
    }

    @Transactional
    public List<Playlist> syncChannelPlaylists(UUID channelId) {
        YouTubeChannel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found"));

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            com.google.api.services.youtube.model.PlaylistListResponse response = youtube.playlists()
                    .list(List.of("snippet"))
                    .setChannelId(channel.getChannelId())
                    .setMaxResults(50L)
                    .execute();

            if (response.getItems() != null) {
                for (com.google.api.services.youtube.model.Playlist item : response.getItems()) {
                    String ytId = item.getId();
                    String title = item.getSnippet().getTitle();

                    playlistRepository.findByChannelIdAndYoutubePlaylistId(channel.getId(), ytId)
                            .orElseGet(() -> playlistRepository.save(Playlist.builder()
                                    .channel(channel)
                                    .youtubePlaylistId(ytId)
                                    .title(title)
                                    .build()));
                }
            }

            return playlistRepository.findByChannelId(channel.getId());

        } catch (GoogleJsonResponseException e) {
            throw errorClassifier.classifyException(e);
        } catch (Exception e) {
            log.error("Failed to sync playlists for channel {}", channel.getChannelId(), e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to sync playlists: " + e.getMessage(), e);
        }
    }
}
