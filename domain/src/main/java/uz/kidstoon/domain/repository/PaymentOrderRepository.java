package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.domain.entity.PaymentOrder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, UUID> {
    Optional<PaymentOrder> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentOrder> findByProviderAndExternalTransactionId(PaymentProviderType provider, String externalTransactionId);
    List<PaymentOrder> findByProviderAndExternalTransactionIdIsNotNullAndCreatedAtBetweenOrderByCreatedAtAsc(
            PaymentProviderType provider, Instant start, Instant end
    );
    Page<PaymentOrder> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    Page<PaymentOrder> findByStatusOrderByCreatedAtDesc(PaymentOrderStatus status, Pageable pageable);
}
