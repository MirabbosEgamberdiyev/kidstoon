package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.domain.entity.DistributionTarget;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DistributionTargetRepository extends JpaRepository<DistributionTarget, UUID> {

    List<DistributionTarget> findByTenantId(UUID tenantId);

    Optional<DistributionTarget> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            SELECT t FROM DistributionTarget t
            JOIN FETCH t.job j
            LEFT JOIN FETCH j.tenant
            JOIN FETCH t.tenant
            JOIN FETCH t.channel c
            JOIN FETCH c.account
            WHERE t.id = :id
            """)
    Optional<DistributionTarget> findByIdWithAssociations(@Param("id") UUID id);

    List<DistributionTarget> findByTenantIdAndStatus(UUID tenantId, DistributionStatus status);

    List<DistributionTarget> findByJobId(UUID jobId);

    List<DistributionTarget> findByJobIdAndTenantId(UUID jobId, UUID tenantId);

    List<DistributionTarget> findByChannelId(UUID channelId);

    List<DistributionTarget> findByChannelIdAndTenantId(UUID channelId, UUID tenantId);

    List<DistributionTarget> findByStatus(DistributionStatus status);

    List<DistributionTarget> findByChannelIdAndStatus(UUID channelId, DistributionStatus status);

    Optional<DistributionTarget> findFirstByYoutubeVideoIdIgnoreCase(String youtubeVideoId);

    Optional<DistributionTarget> findByIdempotencyKey(String idempotencyKey);

    boolean existsByJobIdAndChannelIdAndFormatAndLanguage(
            UUID jobId, UUID channelId, VideoFormat format, String language
    );

    @Query("SELECT t FROM DistributionTarget t WHERE t.status = 'SCHEDULED' AND t.publishAt <= :now")
    List<DistributionTarget> findReadyForScheduledPublish(@Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE DistributionTarget t SET t.status = :newStatus WHERE t.id = :id AND t.status = :expectedStatus")
    int claimTargetStatus(
            @Param("id") UUID id,
            @Param("expectedStatus") DistributionStatus expectedStatus,
            @Param("newStatus") DistributionStatus newStatus
    );

    @Query("SELECT COUNT(t) FROM DistributionTarget t WHERE t.channel.id = :channelId AND t.status IN ('PUBLISHED', 'SCHEDULED') AND t.createdAt >= :since")
    long countUploadsSince(@Param("channelId") UUID channelId, @Param("since") Instant since);

    @Query("SELECT COUNT(t) FROM DistributionTarget t WHERE t.tenant.id = :tenantId AND t.status IN ('PUBLISHED', 'SCHEDULED') AND t.createdAt >= :since")
    long countTenantUploadsSince(@Param("tenantId") UUID tenantId, @Param("since") Instant since);

    @Query("SELECT t FROM DistributionTarget t WHERE (t.publishAt BETWEEN :start AND :end) OR (t.publishAt IS NULL AND t.createdAt BETWEEN :start AND :end) ORDER BY COALESCE(t.publishAt, t.createdAt) ASC")
    List<DistributionTarget> findForCalendarRange(@Param("start") Instant start, @Param("end") Instant end);

    @Query("SELECT t FROM DistributionTarget t WHERE t.tenant.id = :tenantId AND ((t.publishAt BETWEEN :start AND :end) OR (t.publishAt IS NULL AND t.createdAt BETWEEN :start AND :end)) ORDER BY COALESCE(t.publishAt, t.createdAt) ASC")
    List<DistributionTarget> findForCalendarRangeByTenant(@Param("tenantId") UUID tenantId, @Param("start") Instant start, @Param("end") Instant end);
}
