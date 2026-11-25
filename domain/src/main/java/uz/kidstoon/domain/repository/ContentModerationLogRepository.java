package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.ContentModerationLog;

import java.util.List;
import java.util.UUID;

@Repository
public interface ContentModerationLogRepository extends JpaRepository<ContentModerationLog, UUID> {
    List<ContentModerationLog> findByJobIdOrderByCreatedAtDesc(UUID jobId);
    Page<ContentModerationLog> findByTenantId(UUID tenantId, Pageable pageable);
    long countByTenantId(UUID tenantId);
}
