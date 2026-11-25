package uz.kidstoon.common.messaging;

import uz.kidstoon.common.enums.StageType;

/**
 * Shared RabbitMQ exchange, queue, routing-key, and retry-delay constants used across
 * pipeline, render, youtube, scheduler, and API modules.
 */
public final class PipelineQueues {

    private PipelineQueues() {
    }

    public static final String PIPELINE_EXCHANGE = "kidstoon.pipeline";
    public static final String PIPELINE_RETRY_EXCHANGE = "kidstoon.pipeline.retry";
    public static final String PIPELINE_DLX = "kidstoon.pipeline.dlx";

    // Primary Stage & Status Queues
    public static final String QUEUE_SCRIPT = "pipeline.script";
    public static final String QUEUE_CHARACTERS = "pipeline.characters";
    public static final String QUEUE_MUSIC = "pipeline.music";
    public static final String QUEUE_IMAGES = "pipeline.images";
    public static final String QUEUE_CLIPS = "pipeline.clips";
    public static final String QUEUE_RENDER = "pipeline.render";
    public static final String QUEUE_DISTRIBUTION = "pipeline.distribution";
    public static final String QUEUE_JOB_STATUS = "pipeline.status";

    // Delayed Retry Queues (TTL -> DLX back to primary PIPELINE_EXCHANGE)
    public static final String QUEUE_SCRIPT_RETRY = "pipeline.script.retry";
    public static final String QUEUE_CHARACTERS_RETRY = "pipeline.characters.retry";
    public static final String QUEUE_MUSIC_RETRY = "pipeline.music.retry";
    public static final String QUEUE_IMAGES_RETRY = "pipeline.images.retry";
    public static final String QUEUE_CLIPS_RETRY = "pipeline.clips.retry";
    public static final String QUEUE_RENDER_RETRY = "pipeline.render.retry";
    public static final String QUEUE_DISTRIBUTION_RETRY = "pipeline.distribution.retry";

    // Primary Routing Keys
    public static final String RK_SCRIPT = "stage.script";
    public static final String RK_CHARACTERS = "stage.characters";
    public static final String RK_MUSIC = "stage.music";
    public static final String RK_IMAGES = "stage.images";
    public static final String RK_CLIPS = "stage.clips";
    public static final String RK_RENDER = "stage.render";
    public static final String RK_DISTRIBUTION = "stage.distribution";
    public static final String RK_JOB_STATUS = "event.job_status_changed";

    // Retry Routing Keys
    public static final String RK_SCRIPT_RETRY = "stage.script.retry";
    public static final String RK_CHARACTERS_RETRY = "stage.characters.retry";
    public static final String RK_MUSIC_RETRY = "stage.music.retry";
    public static final String RK_IMAGES_RETRY = "stage.images.retry";
    public static final String RK_CLIPS_RETRY = "stage.clips.retry";
    public static final String RK_RENDER_RETRY = "stage.render.retry";
    public static final String RK_DISTRIBUTION_RETRY = "stage.distribution.retry";

    public static final long DEFAULT_RETRY_BASE_DELAY_MS = 30_000L;
    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    public static String routingKeyForStage(StageType stage) {
        if (stage == null) {
            throw new IllegalArgumentException("StageType must not be null");
        }
        return switch (stage) {
            case SCRIPT -> RK_SCRIPT;
            case CHARACTERS -> RK_CHARACTERS;
            case MUSIC -> RK_MUSIC;
            case IMAGES -> RK_IMAGES;
            case CLIPS -> RK_CLIPS;
            case RENDER -> RK_RENDER;
            case DISTRIBUTION -> RK_DISTRIBUTION;
        };
    }

    public static String retryRoutingKeyForStage(StageType stage) {
        if (stage == null) {
            throw new IllegalArgumentException("StageType must not be null");
        }
        return switch (stage) {
            case SCRIPT -> RK_SCRIPT_RETRY;
            case CHARACTERS -> RK_CHARACTERS_RETRY;
            case MUSIC -> RK_MUSIC_RETRY;
            case IMAGES -> RK_IMAGES_RETRY;
            case CLIPS -> RK_CLIPS_RETRY;
            case RENDER -> RK_RENDER_RETRY;
            case DISTRIBUTION -> RK_DISTRIBUTION_RETRY;
        };
    }

    /**
     * Exponential backoff delay in milliseconds: baseDelayMs * 2^(attempt - 1), capped at 10 minutes.
     */
    public static long computeRetryDelayMs(int attempt, long baseDelayMs) {
        long safeBase = Math.max(10L, baseDelayMs);
        int exp = Math.max(0, Math.min(attempt - 1, 10));
        long delay = safeBase * (1L << exp);
        return Math.min(delay, 600_000L);
    }
}
