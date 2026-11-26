package uz.kidstoon.providers.resilience;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * Shared HTTP retry/backoff/timeout and streaming helper for external AI providers.
 * Honors HTTP 429 {@code Retry-After} headers and propagates terminal failures without swallowing
 * so upstream CircuitBreakers and RabbitMQ retries engage accurately.
 */
@Slf4j
public final class ProviderHttpSupport {

    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_RETRY_AFTER_MS = 15_000L;

    private ProviderHttpSupport() {
    }

    public static <T> T executeWithRetry(String operation, Supplier<T> supplier) {
        Throwable lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return supplier.get();
            } catch (WebClientResponseException wcre) {
                lastError = wcre;
                int status = wcre.getStatusCode().value();
                boolean dailyQuotaExhausted = status == 429 && isDailyQuotaExhausted(wcre.getResponseBodyAsString());
                boolean retryable = (status == 429 && !dailyQuotaExhausted) || status >= 500;
                if (!retryable || attempt == MAX_ATTEMPTS) {
                    throw wcre;
                }
                long waitMs = computeWaitMs(wcre, attempt);
                log.warn("Provider HTTP {} during {} (attempt {}/{}), retrying in {}ms",
                        status, operation, attempt, MAX_ATTEMPTS, waitMs);
                sleepQuietly(waitMs);
            } catch (Exception e) {
                lastError = e;
                if (attempt == MAX_ATTEMPTS || !isTransientException(e)) {
                    throw e;
                }
                long waitMs = 1_000L * attempt;
                log.warn("Provider transient error during {} (attempt {}/{}): {}. Retrying in {}ms",
                        operation, attempt, MAX_ATTEMPTS, e.getMessage(), waitMs);
                sleepQuietly(waitMs);
            }
        }
        throw new IllegalStateException("Retry loop exhausted unexpectedly for " + operation, lastError);
    }

    /**
     * Streams a potentially large remote media file directly to disk without buffering it in Netty memory codecs.
     */
    public static void streamDownloadToFile(WebClient webClient, String url, Path targetFile, Duration timeout) {
        executeWithRetry("streamDownload", () -> {
            Flux<DataBuffer> body = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToFlux(DataBuffer.class);

            DataBufferUtils.write(body, targetFile, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
                    .block(timeout);
            return null;
        });
    }

    private static boolean isDailyQuotaExhausted(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return false;
        }
        String lower = responseBody.toLowerCase();
        return lower.contains("per day limit exceeded") || lower.contains("daily limit");
    }

    private static long computeWaitMs(WebClientResponseException wcre, int attempt) {
        if (wcre.getStatusCode().value() == 429) {
            String retryAfter = wcre.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
            if (retryAfter != null && !retryAfter.isBlank()) {
                try {
                    long sec = Long.parseLong(retryAfter.trim());
                    return Math.clamp(sec * 1_000L, 10L, MAX_RETRY_AFTER_MS);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 1_000L * (1L << (attempt - 1));
    }

    private static boolean isTransientException(Throwable e) {
        Throwable cur = e;
        while (cur != null) {
            if (cur instanceof WebClientRequestException
                    || cur instanceof java.io.IOException
                    || cur instanceof java.util.concurrent.TimeoutException
                    || cur instanceof io.netty.handler.timeout.TimeoutException
                    || cur instanceof io.netty.channel.ConnectTimeoutException) {
                return true;
            }
            String className = cur.getClass().getName();
            if ("reactor.core.Exceptions$ReactiveException".equals(className) && cur.getCause() == null) {
                return false;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static void sleepQuietly(long waitMs) {
        if (waitMs <= 0) {
            return;
        }
        try {
            Thread.sleep(waitMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while awaiting provider backoff", ie);
        }
    }
}
