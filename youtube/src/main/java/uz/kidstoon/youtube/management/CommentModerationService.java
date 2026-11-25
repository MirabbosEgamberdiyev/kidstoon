package uz.kidstoon.youtube.management;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.Comment;
import com.google.api.services.youtube.model.CommentSnippet;
import com.google.api.services.youtube.model.CommentThread;
import com.google.api.services.youtube.model.CommentThreadListResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.ModerationStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.CommentCache;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.CommentCacheRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.client.YouTubeServiceFactory;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentModerationService {

    private final YouTubeChannelRepository channelRepository;
    private final CommentCacheRepository commentCacheRepository;
    private final GoogleOAuthService oAuthService;
    private final YouTubeServiceFactory serviceFactory;
    private final QuotaManager quotaManager;
    private final YouTubeErrorClassifier errorClassifier;

    /**
     * Polls recent comment threads for a channel.
     * Note: Made-for-Kids content typically has comments disabled by YouTube policy.
     * Catches HTTP 403 commentsDisabled gracefully.
     */
    @Transactional
    public void syncRecentComments(UUID channelId) {
        YouTubeChannel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found"));

        String gcpProjectId = channel.getAccount().getGcpProjectId();
        if (!quotaManager.reserveQuota(gcpProjectId, "commentThreads.list")) {
            log.warn("Quota exceeded for commentThreads.list on project {}", gcpProjectId);
            return;
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            CommentThreadListResponse response = youtube.commentThreads()
                    .list(List.of("snippet"))
                    .setAllThreadsRelatedToChannelId(channel.getChannelId())
                    .setMaxResults(50L)
                    .execute();

            if (response.getItems() != null) {
                for (CommentThread thread : response.getItems()) {
                    CommentSnippet topCommentSnippet = thread.getSnippet().getTopLevelComment().getSnippet();
                    String commentId = thread.getSnippet().getTopLevelComment().getId();
                    String videoId = thread.getSnippet().getVideoId();
                    String author = topCommentSnippet.getAuthorDisplayName();
                    String text = topCommentSnippet.getTextDisplay();

                    commentCacheRepository.findByYoutubeCommentId(commentId)
                            .orElseGet(() -> commentCacheRepository.save(CommentCache.builder()
                                    .channel(channel)
                                    .youtubeCommentId(commentId)
                                    .videoId(videoId != null ? videoId : "")
                                    .author(author != null ? author : "Anonymous")
                                    .text(text != null ? text : "")
                                    .moderationStatus(ModerationStatus.HELD_FOR_REVIEW)
                                    .fetchedAt(Instant.now())
                                    .build()));
                }
            }
            log.info("Synced comment threads for channel {}", channel.getChannelId());

        } catch (GoogleJsonResponseException e) {
            KidsToonException ex = errorClassifier.classifyException(e);
            if (ex.getErrorCode() == ErrorCode.YT_COMMENTS_DISABLED) {
                log.info("Comments are disabled on Made-for-Kids channel {}. Sync skipped normally.", channel.getChannelId());
            } else {
                log.warn("Failed to sync comments for channel {}: {}", channel.getChannelId(), ex.getMessage());
            }
        } catch (Exception e) {
            log.error("Unexpected error syncing comments for channel {}", channel.getChannelId(), e);
        }
    }

    /**
     * Approves, rejects, or marks comment as spam.
     */
    @Transactional
    public void updateModerationStatus(UUID commentCacheId, ModerationStatus newStatus) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        CommentCache comment = commentCacheRepository.findByIdAndTenantId(commentCacheId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Comment not found"));

        comment.setModerationStatus(newStatus);
        commentCacheRepository.save(comment);

        YouTubeChannel channel = comment.getChannel();
        String gcpProjectId = channel.getAccount().getGcpProjectId();

        // Sync with YouTube if status is published/rejected
        if (!quotaManager.reserveQuota(gcpProjectId, "comments.setModerationStatus")) {
            log.warn("Quota exceeded for comments.setModerationStatus. Updated local DB only.");
            return;
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            String ytStatus = switch (newStatus) {
                case PUBLISHED -> "published";
                case REJECTED -> "rejected";
                case HELD_FOR_REVIEW -> "heldForReview";
            };

            youtube.comments().setModerationStatus(
                    Collections.singletonList(comment.getYoutubeCommentId()),
                    ytStatus
            ).execute();

            log.info("Updated YouTube comment {} moderation status to {}", comment.getYoutubeCommentId(), ytStatus);

        } catch (GoogleJsonResponseException e) {
            log.warn("Error updating YouTube moderation status: {}", e.getMessage());
        } catch (Exception e) {
            log.error("Error setting moderation status", e);
        }
    }

    /**
     * Replies to a comment thread.
     */
    @Transactional
    public void replyToComment(UUID commentCacheId, String replyText) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        CommentCache comment = commentCacheRepository.findByIdAndTenantId(commentCacheId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Comment not found"));

        YouTubeChannel channel = comment.getChannel();
        String gcpProjectId = channel.getAccount().getGcpProjectId();

        if (!quotaManager.reserveQuota(gcpProjectId, "comments.insert")) {
            throw new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED);
        }

        try {
            String accessToken = oAuthService.getFreshAccessToken(channel.getAccount());
            YouTube youtube = serviceFactory.createYouTubeClient(accessToken);

            Comment reply = new Comment();
            CommentSnippet snippet = new CommentSnippet();
            snippet.setParentId(comment.getYoutubeCommentId());
            snippet.setTextOriginal(replyText);
            reply.setSnippet(snippet);

            youtube.comments().insert(Collections.singletonList("snippet"), reply).execute();
            log.info("Replied to comment {}", comment.getYoutubeCommentId());

        } catch (GoogleJsonResponseException e) {
            throw errorClassifier.classifyException(e);
        } catch (Exception e) {
            log.error("Failed to post comment reply", e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to reply to comment: " + e.getMessage(), e);
        }
    }

    @Transactional(readOnly = true)
    public Page<CommentCache> getCommentsForModeration(UUID channelId, ModerationStatus status, Pageable pageable) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        if (channelId != null) {
            channelRepository.findByIdAndTenantId(channelId, tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found: " + channelId));
            return commentCacheRepository.findByChannelIdAndTenantIdAndModerationStatus(channelId, tenantId, status, pageable);
        }
        return commentCacheRepository.findByTenantIdAndModerationStatus(tenantId, status, pageable);
    }
}
