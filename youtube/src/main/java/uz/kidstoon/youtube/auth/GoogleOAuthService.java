package uz.kidstoon.youtube.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.netty.http.client.HttpClient;
import uz.kidstoon.common.enums.TokenStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.OAuthToken;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.OAuthTokenRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;
import uz.kidstoon.youtube.vault.TokenVaultService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class GoogleOAuthService {

    private final YouTubeProperties properties;
    private final TokenVaultService tokenVault;
    private final YouTubeAccountRepository accountRepository;
    private final TenantRepository tenantRepository;
    private final OAuthTokenRepository tokenRepository;
    private final YouTubeChannelRepository channelRepository;
    private final ObjectMapper objectMapper;
    private final WebClient webClient;

    private record CachedAccessToken(String token, Instant expiresAt) {}
    private final Map<UUID, CachedAccessToken> accessTokenCache = new ConcurrentHashMap<>();

    private String authEndpoint = "https://accounts.google.com/o/oauth2/v2/auth";
    private String tokenEndpoint = "https://oauth2.googleapis.com/token";
    private String userinfoEndpoint = "https://openidconnect.googleapis.com/v1/userinfo";
    private String channelsEndpoint = "https://www.googleapis.com/youtube/v3/channels";
    private String revokeEndpoint = "https://oauth2.googleapis.com/revoke";

    @Autowired
    public GoogleOAuthService(
            YouTubeProperties properties,
            TokenVaultService tokenVault,
            YouTubeAccountRepository accountRepository,
            TenantRepository tenantRepository,
            OAuthTokenRepository tokenRepository,
            YouTubeChannelRepository channelRepository,
            ObjectMapper objectMapper,
            WebClient.Builder webClientBuilder
    ) {
        this.properties = properties;
        this.tokenVault = tokenVault;
        this.accountRepository = accountRepository;
        this.tenantRepository = tenantRepository;
        this.tokenRepository = tokenRepository;
        this.channelRepository = channelRepository;
        this.objectMapper = objectMapper;
        HttpClient httpClient = HttpClient.create()
                .responseTimeout(Duration.ofSeconds(30));
        this.webClient = (webClientBuilder != null ? webClientBuilder : WebClient.builder())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    public GoogleOAuthService(
            YouTubeProperties properties,
            TokenVaultService tokenVault,
            YouTubeAccountRepository accountRepository,
            TenantRepository tenantRepository,
            OAuthTokenRepository tokenRepository,
            YouTubeChannelRepository channelRepository,
            ObjectMapper objectMapper
    ) {
        this(properties, tokenVault, accountRepository, tenantRepository, tokenRepository,
                channelRepository, objectMapper, WebClient.builder());
    }

    public static final List<String> REQUIRED_SCOPES = List.of(
            "https://www.googleapis.com/auth/youtube.upload",
            "https://www.googleapis.com/auth/youtube",
            "https://www.googleapis.com/auth/youtube.force-ssl",
            "https://www.googleapis.com/auth/yt-analytics.readonly",
            "openid",
            "email",
            "profile"
    );

    /**
     * Generates a cryptographically random PKCE code verifier (64 chars).
     */
    public String generateCodeVerifier() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Computes S256 code challenge for PKCE.
     */
    public String generateCodeChallenge(String codeVerifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate SHA-256 for PKCE challenge", e);
        }
    }

    /**
     * Constructs the Google OAuth 2.0 authorization URL with PKCE parameters.
     */
    public String buildAuthorizationUrl(String state, String codeChallenge) {
        return UriComponentsBuilder.fromHttpUrl(authEndpoint)
                .queryParam("client_id", properties.getClientId())
                .queryParam("redirect_uri", properties.getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", String.join(" ", REQUIRED_SCOPES))
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("include_granted_scopes", "true")
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .build()
                .toUriString();
    }

    /**
     * Exchanges the authorization code and PKCE code_verifier for access and refresh tokens.
     */
    @Transactional
    public YouTubeAccount handleOAuthCallback(String code, String codeVerifier, AppUser connectedBy) {
        log.info("Exchanging authorization code for Google tokens");

        try {
            String tokenResponse = webClient.post()
                    .uri(tokenEndpoint)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData("code", code)
                            .with("client_id", properties.getClientId())
                            .with("client_secret", properties.getClientSecret())
                            .with("redirect_uri", properties.getRedirectUri())
                            .with("grant_type", "authorization_code")
                            .with("code_verifier", codeVerifier))
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(30));

            JsonNode tokenNode = objectMapper.readTree(tokenResponse);
            String accessToken = tokenNode.path("access_token").asText();
            String refreshToken = tokenNode.path("refresh_token").asText();
            int expiresIn = tokenNode.path("expires_in").asInt(3600);

            // Fetch user info from Google userinfo endpoint
            String userInfoResponse = webClient.get()
                    .uri(userinfoEndpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(30));

            JsonNode userNode = objectMapper.readTree(userInfoResponse);
            String googleSub = userNode.path("sub").asText();
            String email = userNode.path("email").asText();
            String name = userNode.path("name").asText(email);

            // Upsert YouTubeAccount scoped to active tenant (P1-16)
            UUID tenantId = TenantContextHolder.requireTenantId();
            Tenant tenant = tenantRepository.getReferenceById(tenantId);

            YouTubeAccount account = accountRepository.findByTenantIdAndGoogleSubject(tenantId, googleSub)
                    .orElseGet(() -> YouTubeAccount.builder()
                            .tenant(tenant)
                            .googleSubject(googleSub)
                            .email(email)
                            .displayName(name)
                            .connectedBy(connectedBy)
                            .tokenStatus(TokenStatus.VALID)
                            .scopes(REQUIRED_SCOPES)
                            .build());

            account.setTokenStatus(TokenStatus.VALID);
            account.setEmail(email);
            account.setDisplayName(name);
            final YouTubeAccount savedAccount = accountRepository.save(account);

            // Store Encrypted Refresh Token in Token Vault
            if (refreshToken != null && !refreshToken.isBlank()) {
                TokenVaultService.EncryptedToken encrypted = tokenVault.encrypt(refreshToken);
                OAuthToken oauthToken = tokenRepository.findByAccountId(savedAccount.getId())
                        .orElseGet(() -> OAuthToken.builder().account(savedAccount).build());

                oauthToken.setEncryptedRefreshToken(encrypted.getCipherTextBase64());
                oauthToken.setIv(encrypted.getIvHex());
                oauthToken.setKeyId(encrypted.getKeyId());
                oauthToken.setAccessTokenExpiresAt(Instant.now().plusSeconds(expiresIn));
                tokenRepository.save(oauthToken);
            }

            // Discover and save managed channels
            discoverAndSyncChannels(accessToken, savedAccount);

            log.info("Successfully connected YouTube account: {} ({})", savedAccount.getEmail(), savedAccount.getId());
            return savedAccount;

        } catch (Exception e) {
            log.error("Failed to exchange code or sync YouTube account", e);
            throw new KidsToonException(ErrorCode.YT_INVALID_GRANT, "Failed to connect YouTube account: " + e.getMessage(), e);
        }
    }

    /**
     * Refreshes access token proactively using the encrypted refresh token from vault.
     */
    public String getFreshAccessToken(YouTubeAccount account) {
        if (account.getId() != null) {
            CachedAccessToken cached = accessTokenCache.get(account.getId());
            if (cached != null && cached.expiresAt().isAfter(Instant.now().plusSeconds(60))) {
                return cached.token();
            }
        }

        OAuthToken tokenEntity = tokenRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.YT_INVALID_GRANT, "No OAuth token record found"));

        String plainRefreshToken = tokenVault.decrypt(
                tokenEntity.getEncryptedRefreshToken(),
                tokenEntity.getIv(),
                tokenEntity.getKeyId()
        );

        try {
            String response = webClient.post()
                    .uri(tokenEndpoint)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData("client_id", properties.getClientId())
                            .with("client_secret", properties.getClientSecret())
                            .with("refresh_token", plainRefreshToken)
                            .with("grant_type", "refresh_token"))
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(30));

            JsonNode node = objectMapper.readTree(response);
            String newAccessToken = node.path("access_token").asText();
            int expiresIn = node.path("expires_in").asInt(3600);

            Instant expiresAt = Instant.now().plusSeconds(expiresIn);
            tokenEntity.setAccessTokenExpiresAt(expiresAt);
            tokenRepository.save(tokenEntity);

            if (account.getId() != null && newAccessToken != null && !newAccessToken.isBlank()) {
                accessTokenCache.put(account.getId(), new CachedAccessToken(newAccessToken, expiresAt));
            }
            return newAccessToken;

        } catch (WebClientResponseException wcre) {
            String errorCode = extractOAuthErrorCode(wcre.getResponseBodyAsString());
            if (wcre.getStatusCode().value() == 400
                    && ("invalid_grant".equalsIgnoreCase(errorCode) || "invalid_client".equalsIgnoreCase(errorCode))) {
                log.error("OAuth refresh rejected with permanent {} (HTTP 400) for account {}; marking NEEDS_RECONNECT",
                        errorCode, account.getId());
                if (account.getId() != null) {
                    accessTokenCache.remove(account.getId());
                }
                account.setTokenStatus(TokenStatus.NEEDS_RECONNECT);
                accountRepository.save(account);
                throw new KidsToonException(ErrorCode.YT_INVALID_GRANT,
                        "Refresh token expired or revoked. Reconnection required.", wcre);
            }
            log.warn("Transient OAuth error (HTTP {}, error={}) refreshing token for account {}; keeping account VALID for retry",
                    wcre.getStatusCode().value(), errorCode, account.getId());
            throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT,
                    "Transient Google OAuth token refresh failure (HTTP " + wcre.getStatusCode().value() + ")", wcre);
        } catch (Exception e) {
            log.warn("Network or parse error refreshing access token for account {}; keeping account status unchanged",
                    account.getId(), e);
            throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT,
                    "Transient error refreshing Google OAuth token: " + e.getMessage(), e);
        }
    }

    private String extractOAuthErrorCode(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            return objectMapper.readTree(body).path("error").asText("");
        } catch (Exception ignored) {
            return "";
        }
    }

    /**
     * Queries channels.list(mine=true) to populate managed channels.
     */
    public List<YouTubeChannel> discoverAndSyncChannels(String accessToken, YouTubeAccount account) {
        try {
            String response = webClient.get()
                    .uri(channelsEndpoint + "?part=snippet,status,contentDetails&mine=true")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(30));

            JsonNode root = objectMapper.readTree(response);
            JsonNode items = root.path("items");
            List<YouTubeChannel> channels = new ArrayList<>();

            if (items.isArray()) {
                for (JsonNode item : items) {
                    String channelId = item.path("id").asText();
                    JsonNode snippet = item.path("snippet");
                    String title = snippet.path("title").asText();
                    String handle = snippet.path("customUrl").asText("");
                    String defaultLang = snippet.path("defaultLanguage").asText("uz");

                    YouTubeChannel channel = channelRepository.findByChannelId(channelId)
                            .orElseGet(() -> YouTubeChannel.builder()
                                    .account(account)
                                    .channelId(channelId)
                                    .build());

                    channel.setTitle(title);
                    channel.setHandle(handle);
                    channel.setDefaultLanguage(defaultLang);
                    channel.setActive(true);
                    channel.setVerifiedForCustomThumbnails(true); // Default assume true; caught in post-upload if unverified

                    channels.add(channelRepository.save(channel));
                    log.info("Discovered channel: {} ({}) for account {}", title, channelId, account.getEmail());
                }
            }
            return channels;

        } catch (Exception e) {
            log.error("Failed to discover YouTube channels", e);
            throw new KidsToonException(ErrorCode.YT_FORBIDDEN, "Failed to list channels: " + e.getMessage(), e);
        }
    }

    /**
     * Revokes token at Google Identity and disconnects account.
     */
    @Transactional
    public void disconnectAccount(YouTubeAccount account) {
        if (account.getId() != null) {
            accessTokenCache.remove(account.getId());
        }
        tokenRepository.findByAccountId(account.getId()).ifPresent(tokenEntity -> {
            try {
                String refreshToken = tokenVault.decrypt(
                        tokenEntity.getEncryptedRefreshToken(),
                        tokenEntity.getIv(),
                        tokenEntity.getKeyId()
                );
                webClient.post()
                        .uri(revokeEndpoint)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(BodyInserters.fromFormData("token", refreshToken))
                        .retrieve()
                        .toBodilessEntity()
                        .block(Duration.ofSeconds(15));
            } catch (Exception e) {
                log.warn("Error revoking token at Google endpoint: {}", e.getMessage());
            }
            tokenRepository.delete(tokenEntity);
        });

        account.setTokenStatus(TokenStatus.REVOKED);
        accountRepository.save(account);
        log.info("Account {} revoked and disconnected", account.getEmail());
    }
}
