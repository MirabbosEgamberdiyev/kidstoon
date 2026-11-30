package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.UserAuthToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserAuthTokenRepository extends JpaRepository<UserAuthToken, UUID> {

    @Query("SELECT t FROM UserAuthToken t JOIN FETCH t.user WHERE t.tokenHash = :hash AND t.purpose = :purpose")
    Optional<UserAuthToken> findByTokenHashAndPurpose(@Param("hash") String hash,
                                                      @Param("purpose") UserAuthToken.Purpose purpose);

    /** Atomically marks the token used; returns 1 only for the single caller that wins (single-use, race-safe). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE UserAuthToken t SET t.usedAt = :now WHERE t.id = :id AND t.usedAt IS NULL AND t.expiresAt > :now")
    int consume(@Param("id") UUID id, @Param("now") Instant now);

    /** Invalidates all outstanding tokens of a purpose for a user (a newly issued token supersedes older ones). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE UserAuthToken t SET t.usedAt = :now WHERE t.user.id = :userId AND t.purpose = :purpose AND t.usedAt IS NULL")
    int invalidateOutstanding(@Param("userId") UUID userId,
                              @Param("purpose") UserAuthToken.Purpose purpose,
                              @Param("now") Instant now);

    boolean existsByUserIdAndPurposeAndCreatedAtAfter(UUID userId, UserAuthToken.Purpose purpose, Instant after);

    @Modifying
    @Query("DELETE FROM UserAuthToken t WHERE t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
