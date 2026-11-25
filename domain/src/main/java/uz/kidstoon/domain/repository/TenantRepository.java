package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.domain.entity.Tenant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByIdAndStatus(UUID id, TenantStatus status);

    boolean existsByNameIgnoreCase(String name);

    List<Tenant> findByFlaggedForReviewTrue();
}
