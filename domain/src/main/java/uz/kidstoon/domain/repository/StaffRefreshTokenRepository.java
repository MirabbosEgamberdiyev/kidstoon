package uz.kidstoon.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.kidstoon.domain.entity.StaffRefreshToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface StaffRefreshTokenRepository extends JpaRepository<StaffRefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StaffRefreshToken> findWithLockByTokenHash(String tokenHash);

    Optional<StaffRefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE StaffRefreshToken srt SET srt.revoked = true, srt.revokedAt = :now "
            + "WHERE srt.staff.id = :staffId AND srt.revoked = false")
    void revokeAllByStaffId(@Param("staffId") UUID staffId, @Param("now") Instant now);
}
