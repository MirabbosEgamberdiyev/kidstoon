package uz.kidstoon.youtube.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uz.kidstoon.common.enums.TokenStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.OAuthToken;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.repository.OAuthTokenRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;
import uz.kidstoon.youtube.vault.TokenVaultService;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoogleOAuthServiceReliabilityTest {

    @Mock private TokenVaultService tokenVault;
    @Mock private YouTubeAccountRepository accountRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private OAuthTokenRepository tokenRepository;
    @Mock private YouTubeChannelRepository channelRepository;

    private GoogleOAuthService oauthService;
    private YouTubeAccount account;
    private OAuthToken tokenEntity;

    @BeforeEach
    void setUp() {
        YouTubeProperties props = new YouTubeProperties();
        props.setClientId("client-id");
        props.setClientSecret("client-secret");
        props.setRedirectUri("http://localhost:8080/cb");

        oauthService = new GoogleOAuthService(
                props, tokenVault, accountRepository, tenantRepository,
                tokenRepository, channelRepository, new ObjectMapper()
        );

        account = YouTubeAccount.builder()
                .email("kids@kidstoon.uz")
                .tokenStatus(TokenStatus.VALID)
                .build();
        account.setId(UUID.randomUUID());

        tokenEntity = OAuthToken.builder()
                .account(account)
                .encryptedRefreshToken("enc")
                .iv("010203")
                .keyId("v1")
                .build();
    }

    @Test
    @DisplayName("P1-15: Transient 503 during refresh must NOT mark YouTube account as NEEDS_RECONNECT")
    void shouldNotMarkNeedsReconnectOnTransient503Error() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/token", ex -> {
            byte[] err = "{\"error\":\"temporarily_unavailable\"}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(503, err.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();
        try {
            ReflectionTestUtils.setField(oauthService, "tokenEndpoint", "http://localhost:" + server.getAddress().getPort() + "/token");
            when(tokenRepository.findByAccountId(account.getId())).thenReturn(Optional.of(tokenEntity));
            when(tokenVault.decrypt(anyString(), anyString(), anyString())).thenReturn("plain-refresh");

            assertThatThrownBy(() -> oauthService.getFreshAccessToken(account))
                    .isInstanceOf(KidsToonException.class)
                    .satisfies(e -> assertThat(((KidsToonException) e).getErrorCode()).isNotEqualTo(ErrorCode.YT_INVALID_GRANT));

            assertThat(account.getTokenStatus()).isEqualTo(TokenStatus.VALID);
            verify(accountRepository, never()).save(any());
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("P1-15: HTTP 400 invalid_grant marks YouTube account as NEEDS_RECONNECT")
    void shouldMarkNeedsReconnectOnlyOnInvalidGrant400() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/token", ex -> {
            byte[] err = "{\"error\":\"invalid_grant\",\"error_description\":\"Token has been expired or revoked.\"}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(400, err.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();
        try {
            ReflectionTestUtils.setField(oauthService, "tokenEndpoint", "http://localhost:" + server.getAddress().getPort() + "/token");
            when(tokenRepository.findByAccountId(account.getId())).thenReturn(Optional.of(tokenEntity));
            when(tokenVault.decrypt(anyString(), anyString(), anyString())).thenReturn("plain-refresh");

            assertThatThrownBy(() -> oauthService.getFreshAccessToken(account))
                    .isInstanceOf(KidsToonException.class)
                    .satisfies(e -> assertThat(((KidsToonException) e).getErrorCode()).isEqualTo(ErrorCode.YT_INVALID_GRANT));

            assertThat(account.getTokenStatus()).isEqualTo(TokenStatus.NEEDS_RECONNECT);
            verify(accountRepository).save(account);
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Access token is cached in memory until 60s before expiry")
    void shouldCacheAccessTokenBetweenRefreshCalls() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/token", ex -> {
            callCount.incrementAndGet();
            byte[] ok = "{\"access_token\":\"cached-token-123\",\"expires_in\":3600}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, ok.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(ok);
            }
        });
        server.start();
        try {
            ReflectionTestUtils.setField(oauthService, "tokenEndpoint", "http://localhost:" + server.getAddress().getPort() + "/token");
            when(tokenRepository.findByAccountId(account.getId())).thenReturn(Optional.of(tokenEntity));
            when(tokenVault.decrypt(anyString(), anyString(), anyString())).thenReturn("plain-refresh");

            String t1 = oauthService.getFreshAccessToken(account);
            String t2 = oauthService.getFreshAccessToken(account);

            assertThat(t1).isEqualTo("cached-token-123");
            assertThat(t2).isEqualTo("cached-token-123");
            assertThat(callCount.get()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("disconnectAccount revokes token via POST form body and never leaks refresh token in query string")
    void shouldRevokeTokenInPostFormBodyNotQueryString() throws Exception {
        AtomicReference<String> capturedQuery = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/revoke", ex -> {
            capturedQuery.set(ex.getRequestURI().getQuery());
            capturedBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        server.start();
        try {
            ReflectionTestUtils.setField(oauthService, "revokeEndpoint", "http://localhost:" + server.getAddress().getPort() + "/revoke");
            when(tokenRepository.findByAccountId(account.getId())).thenReturn(Optional.of(tokenEntity));
            when(tokenVault.decrypt(anyString(), anyString(), anyString())).thenReturn("secret-refresh-xyz");

            oauthService.disconnectAccount(account);

            assertThat(capturedQuery.get()).isNull();
            assertThat(capturedBody.get()).contains("token=secret-refresh-xyz");
            assertThat(account.getTokenStatus()).isEqualTo(TokenStatus.REVOKED);
        } finally {
            server.stop(0);
        }
    }
}
