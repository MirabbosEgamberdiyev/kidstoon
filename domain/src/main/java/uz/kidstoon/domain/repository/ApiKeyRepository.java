package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.ApiKey;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    List<ApiKey> findByTenantIdAndRevokedFalseOrderByCreatedAtDesc(UUID tenantId);

    Optional<ApiKey> findByKeyHashAndRevokedFalse(String keyHash);

    Optional<ApiKey> findByIdAndTenantId(UUID id, UUID tenantId);
}
