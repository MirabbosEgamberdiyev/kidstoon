package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Subscription;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    Optional<Subscription> findFirstByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    java.util.List<Subscription> findByPlanIdAndStatus(UUID planId, uz.kidstoon.common.enums.SubscriptionStatus status);
}
