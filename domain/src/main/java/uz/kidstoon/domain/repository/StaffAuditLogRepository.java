package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.StaffAuditLog;

import java.util.List;
import java.util.UUID;

@Repository
public interface StaffAuditLogRepository extends JpaRepository<StaffAuditLog, UUID> {

    List<StaffAuditLog> findByTargetTenantIdOrderByCreatedAtDesc(UUID targetTenantId);

    List<StaffAuditLog> findByStaffUserIdOrderByCreatedAtDesc(UUID staffUserId);

    Page<StaffAuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    java.util.Optional<StaffAuditLog> findFirstByOrderByCreatedAtDesc();
}
