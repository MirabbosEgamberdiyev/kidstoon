package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.StylePreset;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface StylePresetRepository extends JpaRepository<StylePreset, UUID> {

    @Query("SELECT s FROM StylePreset s WHERE s.tenant IS NULL OR s.tenant.id = :tenantId")
    List<StylePreset> findAvailableByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT s FROM StylePreset s WHERE s.id = :id AND (s.tenant IS NULL OR s.tenant.id = :tenantId)")
    Optional<StylePreset> findAvailableById(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    Optional<StylePreset> findByIdAndTenantId(UUID id, UUID tenantId);
}
