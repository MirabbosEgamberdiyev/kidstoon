package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.TenantBudgetGuard;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantBudgetGuardRepository extends JpaRepository<TenantBudgetGuard, UUID> {
    Optional<TenantBudgetGuard> findByTenantId(UUID tenantId);
}
