package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.RefreshToken;
import uz.kidstoon.domain.repository.RefreshTokenRepository;
import uz.kidstoon.domain.repository.StaffRefreshTokenRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Isolates refresh-token revocation into an independent transaction so reuse-detection
 * session termination is never rolled back when the caller throws an exception.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenRevocationService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final StaffRefreshTokenRepository staffRefreshTokenRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllUserSessionsInNewTx(UUID userId) {
        var activeTokens = refreshTokenRepository.findByUserIdAndRevokedFalse(userId);
        Instant now = Instant.now();
        for (RefreshToken t : activeTokens) {
            t.setRevoked(true);
            t.setRevokedAt(now);
        }
        refreshTokenRepository.saveAll(activeTokens);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllStaffSessionsInNewTx(UUID staffId) {
        staffRefreshTokenRepository.revokeAllByStaffId(staffId, Instant.now());
    }
}
