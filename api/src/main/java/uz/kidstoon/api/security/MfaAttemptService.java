package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.MfaTicketAttempt;
import uz.kidstoon.domain.repository.MfaTicketAttemptRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Enforces a hard 5-attempt limit per MFA challenge/enrollment ticket in independent
 * transactions so invalid attempts persist even when verification throws an exception.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MfaAttemptService {

    public static final int MAX_ATTEMPTS = 5;

    private final MfaTicketAttemptRepository repository;

    @Transactional(readOnly = true)
    public void ensureTicketUsable(String jti, Instant expiresAt) {
        if (expiresAt != null && expiresAt.isBefore(Instant.now())) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "MFA challenge has expired");
        }
        repository.findById(jti).ifPresent(ticket -> {
            if (ticket.getAttempts() >= MAX_ATTEMPTS) {
                throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                        "MFA challenge invalidated after maximum failed attempts");
            }
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedAttempt(String jti, UUID subjectId, String realm, Instant expiresAt) {
        MfaTicketAttempt ticket = repository.findWithLockByJti(jti)
                .orElseGet(() -> MfaTicketAttempt.builder()
                        .jti(jti)
                        .subjectId(subjectId)
                        .realm(realm)
                        .attempts(0)
                        .expiresAt(expiresAt != null ? expiresAt : Instant.now().plusSeconds(300))
                        .build());

        int next = ticket.getAttempts() + 1;
        ticket.setAttempts(next);
        repository.save(ticket);
        if (next >= MAX_ATTEMPTS) {
            log.warn("MFA ticket {} for {} {} exhausted after {} failed attempts", jti, realm, subjectId, next);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void consumeTicket(String jti, UUID subjectId, String realm, Instant expiresAt) {
        MfaTicketAttempt ticket = repository.findWithLockByJti(jti)
                .orElseGet(() -> MfaTicketAttempt.builder()
                        .jti(jti)
                        .subjectId(subjectId)
                        .realm(realm)
                        .attempts(MAX_ATTEMPTS)
                        .expiresAt(expiresAt != null ? expiresAt : Instant.now().plusSeconds(300))
                        .build());
        ticket.setAttempts(MAX_ATTEMPTS);
        repository.save(ticket);
    }
}
