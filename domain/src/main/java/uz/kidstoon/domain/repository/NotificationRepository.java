package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Notification;

import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    java.util.Optional<Notification> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<Notification> findByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId, Pageable pageable);

    Page<Notification> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    long countByTenantIdAndUserIdAndReadFalse(UUID tenantId, UUID userId);

    long countByTenantIdAndReadFalse(UUID tenantId);

    @org.springframework.transaction.annotation.Transactional
    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.tenant.id = :tenantId AND (n.user.id = :userId OR n.user IS NULL)")
    int markAllAsRead(@Param("tenantId") UUID tenantId, @Param("userId") UUID userId);
}
