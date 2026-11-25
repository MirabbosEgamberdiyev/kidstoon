package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.SseTicket;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SseTicketRepository extends JpaRepository<SseTicket, String> {

    Optional<SseTicket> findByTicket(String ticket);

    @Modifying
    @Query("UPDATE SseTicket t SET t.consumedAt = :now "
            + "WHERE t.ticket = :ticket AND t.jobId = :jobId AND t.consumedAt IS NULL AND t.expiresAt > :now")
    int consumeAtomically(@Param("ticket") String ticket, @Param("jobId") UUID jobId, @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM SseTicket t WHERE t.expiresAt < :cutoff OR (t.consumedAt IS NOT NULL AND t.consumedAt < :cutoff)")
    int deleteExpiredOrConsumedBefore(@Param("cutoff") Instant cutoff);
}
