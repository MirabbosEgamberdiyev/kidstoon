package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.ProviderCallLog;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface ProviderCallLogRepository extends JpaRepository<ProviderCallLog, UUID> {
    List<ProviderCallLog> findByJobIdOrderByCreatedAtAsc(UUID jobId);
    Page<ProviderCallLog> findByTenantId(UUID tenantId, Pageable pageable);
    List<ProviderCallLog> findByTenantIdAndCreatedAtAfter(UUID tenantId, Instant after);
}
