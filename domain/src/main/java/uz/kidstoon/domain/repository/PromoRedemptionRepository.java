package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.PromoRedemption;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PromoRedemptionRepository extends JpaRepository<PromoRedemption, UUID> {
    boolean existsByPromoCodeIdAndTenantId(UUID promoCodeId, UUID tenantId);
    boolean existsByPromoCodeIdAndDeviceFingerprint(UUID promoCodeId, String deviceFingerprint);
}
