package uz.kidstoon.api.sse;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Issues and validates short-lived, single-use signed tickets for Server-Sent Events (SSE).
 * Standard HTML5 EventSource does not support custom Authorization headers; this mechanism
 * allows authenticated clients to obtain a 60-second ticket to establish an SSE stream.
 */
@Slf4j
@Service
public class SseTicketService {

    private static final long TICKET_TTL_SECONDS = 60L;

    @Data
    @Builder
    public static class SseTicket {
        private String ticket;
        private UUID jobId;
        private UUID userId;
        private Instant expiresAt;
    }

    private final Map<String, SseTicket> activeTickets = new ConcurrentHashMap<>();

    /**
     * Issues a short-lived ticket valid for connecting to the specified job's SSE stream.
     */
    public SseTicket issueTicket(UUID jobId, UUID userId) {
        cleanExpiredTickets();

        String ticketId = UUID.randomUUID().toString().replace("-", "") + Long.toHexString(System.currentTimeMillis());
        Instant expiresAt = Instant.now().plusSeconds(TICKET_TTL_SECONDS);

        SseTicket ticket = SseTicket.builder()
                .ticket(ticketId)
                .jobId(jobId)
                .userId(userId)
                .expiresAt(expiresAt)
                .build();

        activeTickets.put(ticketId, ticket);
        log.debug("Issued SSE ticket for jobId {} (expires at {})", jobId, expiresAt);
        return ticket;
    }

    /**
     * Validates and consumes the provided SSE ticket for the given jobId.
     */
    public boolean validateAndConsumeTicket(String ticketId, UUID jobId) {
        if (ticketId == null || ticketId.isBlank() || jobId == null) {
            return false;
        }

        SseTicket ticket = activeTickets.remove(ticketId);
        if (ticket == null) {
            log.warn("SSE ticket '{}' not found or already consumed", ticketId);
            return false;
        }

        if (Instant.now().isAfter(ticket.getExpiresAt())) {
            log.warn("SSE ticket '{}' expired at {}", ticketId, ticket.getExpiresAt());
            return false;
        }

        if (!jobId.equals(ticket.getJobId())) {
            log.warn("SSE ticket '{}' was issued for jobId {}, but used for jobId {}", ticketId, ticket.getJobId(), jobId);
            return false;
        }

        return true;
    }

    private void cleanExpiredTickets() {
        Instant now = Instant.now();
        activeTickets.entrySet().removeIf(entry -> now.isAfter(entry.getValue().getExpiresAt()));
    }
}
