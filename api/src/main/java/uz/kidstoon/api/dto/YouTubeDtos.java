package uz.kidstoon.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.ModerationStatus;
import uz.kidstoon.common.enums.TokenStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class YouTubeDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OAuthInitiateResponse {
        private String authorizationUrl;
        private String state;
        private String codeVerifier;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class YouTubeAccountResponse {
        private UUID id;
        private String googleSubject;
        private String email;
        private String displayName;
        private TokenStatus tokenStatus;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class YouTubeChannelResponse {
        private UUID id;
        private UUID accountId;
        private String channelId;
        private String title;
        private String handle;
        private String defaultLanguage;
        private String defaultPrivacy;
        private boolean madeForKidsDefault;
        private boolean verifiedForCustomThumbnails;
        private boolean active;
        private String timezone;
        @Builder.Default
        private List<String> tagsDefault = new ArrayList<>();
        private String descriptionFooter;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateChannelRequest {
        private String defaultLanguage;
        private String defaultPrivacy;
        private Boolean madeForKidsDefault;
        private List<String> tagsDefault;
        private String descriptionFooter;
        private Boolean active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentResponse {
        private UUID id;
        private UUID channelId;
        private String channelTitle;
        private String videoId;
        private String youtubeCommentId;
        private String author;
        private String text;
        private ModerationStatus moderationStatus;
        private Instant fetchedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentModerationRequest {
        @NotNull
        private ModerationStatus status;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentReplyRequest {
        @NotBlank
        private String replyText;
    }
}
