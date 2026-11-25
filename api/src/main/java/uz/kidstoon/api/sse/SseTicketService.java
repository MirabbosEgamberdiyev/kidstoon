package uz.kidstoon.api.sse;

import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.SseTicket;
import uz.kidstoon.domain.repository.SseTicketRepository;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues and atomically consumes DB-persisted single-use short-lived tickets for Server-Sent Events (SSE).
 * Standard HTML5 EventSource does not support custom Authorization headers; this mechanism
 * allows authenticated clients to obtain a 60-second single-use ticket scoped to tenant & job.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SseTicketService {

    private static final long TICKET_TTL_SECONDS = 60L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SseTicketRepository sseTicketRepository;

    @Data
    @Builder
    public static class IssuedSseTicket {
        private String ticket;
        private UUID tenantId;
        private UUID jobId;
        private UUID userId;
        private Instant expiresAt;
    }

    @Transactional
    public IssuedSseTicket issueTicket(UUID jobId, UUID userId) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        return issueTicket(jobId, tenantId, userId);
    }

    @Transactional
    public IssuedSseTicket issueTicket(UUID jobId, UUID tenantId, UUID userId) {
        Instant now = Instant.now();
        sseTicketRepository.deleteExpiredOrConsumedBefore(now.minusSeconds(300));

        byte[] entropy = new byte[32];
        SECURE_RANDOM.nextBytes(entropy);
        String ticketToken = Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        Instant expiresAt = now.plusSeconds(TICKET_TTL_SECONDS);

        SseTicket entity = SseTicket.builder()
                .ticket(ticketToken)
                .tenantId(tenantId)
                .jobId(jobId)
                .userId(userId)
                .expiresAt(expiresAt)
                .build();
        sseTicketRepository.save(entity);

        log.debug("Issued DB SSE ticket for jobId {} tenantId {} (expires at {})", jobId, tenantId, expiresAt);
        return IssuedSseTicket.builder()
                .ticket(ticketToken)
                .tenantId(tenantId)
                .jobId(jobId)
                .userId(userId)
                .expiresAt(expiresAt)
                .build();
    }

    /**
     * Atomically validates and marks a single-use SSE ticket as consumed for the given jobId.
     */
    @Transactional
    public Optional<SseTicket> consumeTicket(String ticketToken, UUID jobId) {
        if (ticketToken == null || ticketToken.isBlank() || jobId == null) {
            return Optional.empty();
        }

        int updated = sseTicketRepository.consumeAtomically(ticketToken, jobId, Instant.now());
        if (updated == 0) {
            log.warn("SSE ticket rejected (missing, expired, wrong job, or already consumed) for jobId {}", jobId);
            return Optional.empty();
        }
        return sseTicketRepository.findByTicket(ticketToken);
    }

    @Transactional
    public boolean validateAndConsumeTicket(String ticketToken, UUID jobId) {
        return consumeTicket(ticketToken, jobId).isPresent();
    }
}
