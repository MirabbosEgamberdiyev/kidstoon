package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.WebhookSubscription;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WebhookSubscriptionRepository extends JpaRepository<WebhookSubscription, UUID> {

    List<WebhookSubscription> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<WebhookSubscription> findByTenantIdAndActiveTrue(UUID tenantId);

    List<WebhookSubscription> findByActiveTrue();

    Optional<WebhookSubscription> findByIdAndTenantId(UUID id, UUID tenantId);
}
