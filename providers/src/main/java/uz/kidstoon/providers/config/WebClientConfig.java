package uz.kidstoon.providers.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.transport.ProxyProvider;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
@Configuration
public class WebClientConfig {

    @Bean
    public WebClient.Builder webClientBuilder(
            @Value("${kidstoon.providers.http.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${kidstoon.providers.http.response-timeout-seconds:60}") int responseTimeoutSeconds,
            @Value("${kidstoon.providers.http.max-in-memory-mb:16}") int maxInMemoryMb
    ) {
        int safeConnectMs = Math.max(1_000, connectTimeoutMs);
        int safeResponseSec = Math.max(5, responseTimeoutSeconds);
        int safeBufferBytes = Math.max(1, maxInMemoryMb) * 1024 * 1024;

        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, safeConnectMs)
                .responseTimeout(Duration.ofSeconds(safeResponseSec))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(safeResponseSec, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(safeResponseSec, TimeUnit.SECONDS)));

        httpClient = configureProxyIfPresent(httpClient);

        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(safeBufferBytes))
                .build();

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .exchangeStrategies(strategies);
    }

    private HttpClient configureProxyIfPresent(HttpClient httpClient) {
        String sysHost = System.getProperty("https.proxyHost", System.getProperty("http.proxyHost", ""));
        if (sysHost != null && !sysHost.isBlank()) {
            return httpClient.proxyWithSystemProperties();
        }

        String envProxy = firstNonBlank(
                System.getenv("HTTPS_PROXY"),
                System.getenv("https_proxy"),
                System.getenv("HTTP_PROXY"),
                System.getenv("http_proxy")
        );
        if (envProxy == null) {
            return httpClient;
        }

        try {
            String normalized = envProxy.contains("://") ? envProxy.trim() : "http://" + envProxy.trim();
            URI uri = URI.create(normalized);
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return httpClient;
            }
            int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 8080);
            String nonProxyPattern = buildNonProxyHostsRegex(firstNonBlank(System.getenv("NO_PROXY"), System.getenv("no_proxy")));
            log.info("Configuring Reactor Netty HTTP proxy {}:{} (nonProxyHosts={})", host, port, nonProxyPattern);
            return httpClient.proxy(spec -> {
                ProxyProvider.Builder builder = spec.type(ProxyProvider.Proxy.HTTP)
                        .host(host)
                        .port(port)
                        .nonProxyHosts(nonProxyPattern);
                String userInfo = uri.getUserInfo();
                if (userInfo != null && userInfo.contains(":")) {
                    String[] creds = userInfo.split(":", 2);
                    builder.username(creds[0]).password(u -> creds[1]);
                }
            });
        } catch (Exception e) {
            log.warn("Ignoring malformed HTTP/HTTPS proxy URL '{}': {}", envProxy, e.getMessage());
            return httpClient;
        }
    }

    private static String buildNonProxyHostsRegex(String noProxy) {
        List<String> patterns = new ArrayList<>();
        patterns.add("localhost");
        patterns.add("127\\.0\\.0\\.1");
        patterns.add("0\\.0\\.0\\.0");
        patterns.add("\\[::1\\]");
        if (noProxy != null && !noProxy.isBlank()) {
            for (String raw : noProxy.split(",")) {
                String token = raw.trim().toLowerCase(Locale.ROOT);
                if (token.isEmpty()) {
                    continue;
                }
                if (token.startsWith(".")) {
                    token = "*" + token;
                }
                String escaped = token
                        .replace(".", "\\.")
                        .replace("*", ".*");
                patterns.add(escaped);
            }
        }
        return String.join("|", patterns);
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }
}
