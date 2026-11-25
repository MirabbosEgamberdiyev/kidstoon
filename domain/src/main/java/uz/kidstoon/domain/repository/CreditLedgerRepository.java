package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.CreditLedger;

import java.util.List;
import java.util.UUID;

@Repository
public interface CreditLedgerRepository extends JpaRepository<CreditLedger, UUID> {
    Page<CreditLedger> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    java.util.Optional<CreditLedger> findFirstByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<CreditLedger> findByJobId(UUID jobId);
}
