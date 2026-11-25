package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.AuditLog;

import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Page<AuditLog> findByTenantIdOrderByAtDesc(UUID tenantId, Pageable pageable);
    Page<AuditLog> findByEntityTypeAndEntityIdOrderByAtDesc(String entityType, String entityId, Pageable pageable);
    Page<AuditLog> findAllByOrderByAtDesc(Pageable pageable);
}
