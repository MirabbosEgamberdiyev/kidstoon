package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.domain.entity.JobStageRun;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JobStageRunRepository extends JpaRepository<JobStageRun, UUID> {

    List<JobStageRun> findByJobIdOrderByStartedAtDesc(UUID jobId);

    List<JobStageRun> findByJobIdAndJobTenantIdOrderByStartedAtDesc(UUID jobId, UUID tenantId);

    Optional<JobStageRun> findFirstByJobIdAndStageAndInputHashAndStatus(
            UUID jobId, StageType stage, String inputHash, StageStatus status
    );

    Optional<JobStageRun> findFirstByInputHashAndStatus(String inputHash, StageStatus status);

    List<JobStageRun> findByStatusOrderByCreatedAtDesc(StageStatus status);
}
