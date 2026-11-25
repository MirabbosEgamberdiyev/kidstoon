package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.ApiCostLedger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface ApiCostLedgerRepository extends JpaRepository<ApiCostLedger, UUID> {

    List<ApiCostLedger> findByJobId(UUID jobId);

    List<ApiCostLedger> findByTenantId(UUID tenantId);

    List<ApiCostLedger> findByTenantIdOrderByAtDesc(UUID tenantId);

    @Query("SELECT COALESCE(SUM(c.costUsd), 0) FROM ApiCostLedger c WHERE c.at BETWEEN :start AND :end")
    BigDecimal sumCostBetween(@Param("start") Instant start, @Param("end") Instant end);
}
