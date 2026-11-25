package uz.kidstoon.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.QuotaUsage;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuotaUsageRepository extends JpaRepository<QuotaUsage, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM QuotaUsage q WHERE q.gcpProjectId = :projectId AND q.usageDatePt = :date")
    Optional<QuotaUsage> findByProjectIdAndDateWithLock(
            @Param("projectId") String projectId,
            @Param("date") LocalDate date
    );

    Optional<QuotaUsage> findByGcpProjectIdAndUsageDatePt(String gcpProjectId, LocalDate usageDatePt);
}
