package uz.kidstoon.providers.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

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

        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(safeBufferBytes))
                .build();

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .exchangeStrategies(strategies);
    }
}
