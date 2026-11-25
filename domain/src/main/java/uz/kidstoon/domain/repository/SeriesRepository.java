package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Series;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SeriesRepository extends JpaRepository<Series, UUID> {

    List<Series> findByTenantId(UUID tenantId);

    Optional<Series> findByIdAndTenantId(UUID id, UUID tenantId);
}
