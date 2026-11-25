package uz.kidstoon.common.tracing;

import org.slf4j.MDC;

import java.security.SecureRandom;
import java.util.Map;

/**
 * Standard W3C Trace Context and MDC baggage accessor for RabbitMQ message headers.
 * Ensures distributed trace continuity across async pipeline stages, outbox relay,
 * and background workers.
 */
public final class RabbitMQTraceContextAccessor {

    public static final String HEADER_TRACEPARENT = "traceparent";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_SPAN_ID = "X-Span-Id";
    public static final String HEADER_JOB_ID = "X-Job-Id";

    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";
    public static final String MDC_JOB_ID = "jobId";
    public static final String MDC_STAGE = "stage";

    private static final SecureRandom RANDOM = new SecureRandom();

    private RabbitMQTraceContextAccessor() {
    }

    /**
     * Injects current or newly generated W3C trace context into outgoing RabbitMQ headers.
     */
    public static void injectTraceContext(Map<String, Object> headers, String jobId) {
        String traceId = MDC.get(MDC_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = generateHex(32);
            MDC.put(MDC_TRACE_ID, traceId);
        }

        String spanId = generateHex(16);
        MDC.put(MDC_SPAN_ID, spanId);

        String traceparent = String.format("00-%s-%s-01", traceId, spanId);
        headers.put(HEADER_TRACEPARENT, traceparent);
        headers.put(HEADER_TRACE_ID, traceId);
        headers.put(HEADER_SPAN_ID, spanId);

        if (jobId != null) {
            headers.put(HEADER_JOB_ID, jobId);
            MDC.put(MDC_JOB_ID, jobId);
        }
    }

    /**
     * Extracts trace context from incoming RabbitMQ message headers and populates MDC.
     */
    public static void extractAndSetTraceContext(Map<String, Object> headers) {
        if (headers == null) {
            return;
        }

        String traceId = null;
        String spanId = null;

        Object traceparentObj = headers.get(HEADER_TRACEPARENT);
        if (traceparentObj != null) {
            String tp = traceparentObj.toString();
            String[] parts = tp.split("-");
            if (parts.length >= 4) {
                traceId = parts[1];
                spanId = parts[2];
            }
        }

        if (traceId == null && headers.get(HEADER_TRACE_ID) != null) {
            traceId = headers.get(HEADER_TRACE_ID).toString();
        }
        if (spanId == null && headers.get(HEADER_SPAN_ID) != null) {
            spanId = headers.get(HEADER_SPAN_ID).toString();
        }

        if (traceId == null) {
            traceId = generateHex(32);
        }
        if (spanId == null) {
            spanId = generateHex(16);
        }

        MDC.put(MDC_TRACE_ID, traceId);
        MDC.put(MDC_SPAN_ID, spanId);

        Object jobIdObj = headers.get(HEADER_JOB_ID);
        if (jobIdObj != null) {
            MDC.put(MDC_JOB_ID, jobIdObj.toString());
        }
    }

    /**
     * Clears tracing keys from MDC.
     */
    public static void clearTraceContext() {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_SPAN_ID);
        MDC.remove(MDC_JOB_ID);
        MDC.remove(MDC_STAGE);
    }

    private static String generateHex(int length) {
        byte[] bytes = new byte[length / 2];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(length);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
