package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.CartoonCharacter;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CartoonCharacterRepository extends JpaRepository<CartoonCharacter, UUID> {
    List<CartoonCharacter> findBySeriesId(UUID seriesId);

    List<CartoonCharacter> findByTenantId(UUID tenantId);

    List<CartoonCharacter> findByTenantIdAndSeriesId(UUID tenantId, UUID seriesId);

    Optional<CartoonCharacter> findByIdAndTenantId(UUID id, UUID tenantId);

    List<CartoonCharacter> findAllByIdInAndTenantId(List<UUID> ids, UUID tenantId);
}
