package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.YouTubeDtos.CommentModerationRequest;
import uz.kidstoon.api.dto.YouTubeDtos.CommentReplyRequest;
import uz.kidstoon.api.dto.YouTubeDtos.CommentResponse;
import uz.kidstoon.api.dto.YouTubeDtos.OAuthInitiateResponse;
import uz.kidstoon.api.dto.YouTubeDtos.UpdateChannelRequest;
import uz.kidstoon.api.dto.YouTubeDtos.YouTubeAccountResponse;
import uz.kidstoon.api.dto.YouTubeDtos.YouTubeChannelResponse;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.enums.ModerationStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.CommentCache;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.CommentCacheRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.management.CommentModerationService;

import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "YouTube Integration", description = "OAuth 2.0 PKCE connect, channel settings, and comment moderation")
@RestController
@RequestMapping("/api/v1/youtube")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class YouTubeController {

    private final GoogleOAuthService oAuthService;
    private final CommentModerationService commentModerationService;
    private final YouTubeAccountRepository accountRepository;
    private final YouTubeChannelRepository channelRepository;
    private final CommentCacheRepository commentCacheRepository;

    @Operation(summary = "Initiate Google OAuth 2.0 PKCE flow for channel connection")
    @GetMapping("/oauth/initiate")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_ADMIN)
    public ResponseEntity<OAuthInitiateResponse> initiateOAuth() {
        String codeVerifier = oAuthService.generateCodeVerifier();
        String codeChallenge = oAuthService.generateCodeChallenge(codeVerifier);
        String state = UUID.randomUUID().toString();

        String authUrl = oAuthService.buildAuthorizationUrl(state, codeChallenge);

        return ResponseEntity.ok(OAuthInitiateResponse.builder()
                .authorizationUrl(authUrl)
                .state(state)
                .codeVerifier(codeVerifier)
                .build());
    }

    @Operation(summary = "Handle Google OAuth 2.0 redirect callback and synchronize channels")
    @GetMapping("/oauth/callback")
    public ResponseEntity<YouTubeAccountResponse> handleOAuthCallback(
            @RequestParam String code,
            @RequestParam String codeVerifier,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        log.info("Handling OAuth callback code exchange");
        YouTubeAccount account = oAuthService.handleOAuthCallback(code, codeVerifier, principal != null ? principal.getUser() : null);

        // Discover and sync all managed channels for this account
        String accessToken = oAuthService.getFreshAccessToken(account);
        oAuthService.discoverAndSyncChannels(accessToken, account);

        return ResponseEntity.ok(toAccountResponse(account));
    }

    @Operation(summary = "List all connected Google/YouTube accounts")
    @GetMapping("/accounts")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<YouTubeAccountResponse>> listAccounts() {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<YouTubeAccountResponse> accounts = accountRepository.findByTenantId(tenantId).stream()
                .map(this::toAccountResponse)
                .toList();
        return ResponseEntity.ok(accounts);
    }

    @Operation(summary = "Disconnect and revoke a Google/YouTube account")
    @DeleteMapping("/accounts/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_ADMIN)
    @Transactional
    public ResponseEntity<Void> disconnectAccount(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        YouTubeAccount account = accountRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Account not found: " + id));

        oAuthService.disconnectAccount(account);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List all managed YouTube channels across accounts")
    @GetMapping("/channels")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<YouTubeChannelResponse>> listChannels() {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<YouTubeChannelResponse> channels = channelRepository.findByTenantId(tenantId).stream()
                .map(this::toChannelResponse)
                .toList();
        return ResponseEntity.ok(channels);
    }

    @Operation(summary = "Update default channel settings and publishing presets")
    @PutMapping("/channels/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<YouTubeChannelResponse> updateChannel(
            @PathVariable UUID id,
            @RequestBody UpdateChannelRequest request
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        YouTubeChannel channel = channelRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found: " + id));

        if (request.getDefaultLanguage() != null) channel.setDefaultLanguage(request.getDefaultLanguage());
        if (request.getDefaultPrivacy() != null) channel.setDefaultPrivacy(request.getDefaultPrivacy());
        if (request.getMadeForKidsDefault() != null) channel.setMadeForKidsDefault(request.getMadeForKidsDefault());
        if (request.getTagsDefault() != null) channel.setTagsDefault(request.getTagsDefault());
        if (request.getDescriptionFooter() != null) channel.setDescriptionFooter(request.getDescriptionFooter());
        if (request.getActive() != null) channel.setActive(request.getActive());

        return ResponseEntity.ok(toChannelResponse(channelRepository.save(channel)));
    }

    @Operation(summary = "Get comments awaiting moderation for a channel")
    @GetMapping("/channels/{id}/comments")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<Page<CommentResponse>> getComments(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "HELD_FOR_REVIEW") ModerationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "fetchedAt"));
        Page<CommentCache> comments = commentModerationService.getCommentsForModeration(id, status, pageable);
        return ResponseEntity.ok(comments.map(this::toCommentResponse));
    }

    @Operation(summary = "Moderate a comment (publish, reject, held)")
    @PostMapping("/comments/{id}/moderate")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    public ResponseEntity<Void> moderateComment(
            @PathVariable UUID id,
            @Valid @RequestBody CommentModerationRequest request
    ) {
        commentModerationService.updateModerationStatus(id, request.getStatus());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Post a public reply to a comment thread")
    @PostMapping("/comments/{id}/reply")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    public ResponseEntity<Void> replyToComment(
            @PathVariable UUID id,
            @Valid @RequestBody CommentReplyRequest request
    ) {
        commentModerationService.replyToComment(id, request.getReplyText());
        return ResponseEntity.ok().build();
    }

    private YouTubeAccountResponse toAccountResponse(YouTubeAccount account) {
        return YouTubeAccountResponse.builder()
                .id(account.getId())
                .googleSubject(account.getGoogleSubject())
                .email(account.getEmail())
                .displayName(account.getDisplayName())
                .tokenStatus(account.getTokenStatus())
                .createdAt(account.getCreatedAt())
                .build();
    }

    private YouTubeChannelResponse toChannelResponse(YouTubeChannel channel) {
        return YouTubeChannelResponse.builder()
                .id(channel.getId())
                .accountId(channel.getAccount().getId())
                .channelId(channel.getChannelId())
                .title(channel.getTitle())
                .handle(channel.getHandle())
                .defaultLanguage(channel.getDefaultLanguage())
                .defaultPrivacy(channel.getDefaultPrivacy())
                .madeForKidsDefault(channel.isMadeForKidsDefault())
                .verifiedForCustomThumbnails(channel.isVerifiedForCustomThumbnails())
                .active(channel.isActive())
                .timezone(channel.getTimezone())
                .tagsDefault(channel.getTagsDefault())
                .descriptionFooter(channel.getDescriptionFooter())
                .build();
    }

    private CommentResponse toCommentResponse(CommentCache comment) {
        return CommentResponse.builder()
                .id(comment.getId())
                .channelId(comment.getChannel().getId())
                .channelTitle(comment.getChannel().getTitle())
                .videoId(comment.getVideoId())
                .youtubeCommentId(comment.getYoutubeCommentId())
                .author(comment.getAuthor())
                .text(comment.getText())
                .moderationStatus(comment.getModerationStatus())
                .fetchedAt(comment.getFetchedAt())
                .build();
    }
}
