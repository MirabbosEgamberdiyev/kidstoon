package uz.kidstoon.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.domain.entity.VideoJob;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VideoJobRepository extends JpaRepository<VideoJob, UUID> {

    List<VideoJob> findByStatus(JobStatus status);

    Page<VideoJob> findByStatus(JobStatus status, Pageable pageable);

    Page<VideoJob> findByCreatedById(UUID userId, Pageable pageable);

    Page<VideoJob> findByTenantId(UUID tenantId, Pageable pageable);

    Page<VideoJob> findByTenantIdAndStatus(UUID tenantId, JobStatus status, Pageable pageable);

    Optional<VideoJob> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM VideoJob j WHERE j.id = :id")
    Optional<VideoJob> findByIdWithLock(@Param("id") UUID id);

    long countByTenantIdAndStatus(UUID tenantId, JobStatus status);

    long countByTenantIdAndStatusIn(UUID tenantId, List<JobStatus> statuses);

    @Query("SELECT j FROM VideoJob j WHERE j.status NOT IN ('COMPLETED', 'PARTIALLY_COMPLETED', 'FAILED', 'CANCELLED') AND j.updatedAt < :threshold")
    List<VideoJob> findStuckJobs(@Param("threshold") Instant threshold);

    @Query("SELECT COUNT(j) FROM VideoJob j WHERE j.status = :status")
    long countByStatus(@Param("status") JobStatus status);
}
