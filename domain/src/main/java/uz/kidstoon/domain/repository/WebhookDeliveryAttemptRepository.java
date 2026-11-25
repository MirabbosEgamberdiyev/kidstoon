package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.WebhookDeliveryAttempt;

import java.util.UUID;

@Repository
public interface WebhookDeliveryAttemptRepository extends JpaRepository<WebhookDeliveryAttempt, UUID> {

    Page<WebhookDeliveryAttempt> findBySubscriptionIdOrderByCreatedAtDesc(UUID subscriptionId, Pageable pageable);

    Page<WebhookDeliveryAttempt> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
}
