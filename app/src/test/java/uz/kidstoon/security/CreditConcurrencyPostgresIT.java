package uz.kidstoon.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.storage.service.StorageService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves credit double-spend protection against a real PostgreSQL: many concurrent reservations
 * against one tenant balance with total demand far above the balance.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CreditConcurrencyPostgresIT {

    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        postgres.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockBean
    private ConnectionFactory rabbitConnectionFactory;

    @MockBean
    private StorageService storageService;

    @Autowired
    private CreditService creditService;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private VideoJobRepository videoJobRepository;

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Concurrent reserveCredits never overdraws: exactly floor(balance/cost) succeed, ledger matches")
    void concurrentSpendsNeverOverdraw() throws Exception {
        final long initialBalance = 100L;
        final long cost = 7L;
        final int threads = 40; // total demand 280 >> 100
        final long expectedSuccesses = initialBalance / cost; // 14

        Tenant tenant = tenantRepository.save(Tenant.builder()
                .name("Credit Race " + UUID.randomUUID().toString().substring(0, 6))
                .planId("studio")
                .status(TenantStatus.ACTIVE)
                .build());
        UUID tenantId = tenant.getId();
        creditService.grantCredits(tenantId, initialBalance, CreditLedgerReason.ADMIN_ADJUST, "seed", null);

        List<UUID> jobIds = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            jobIds.add(videoJobRepository.save(VideoJob.builder().tenant(tenant).topic("race " + i)
                    .durationSec(60).status(JobStatus.PENDING).build()).getId());
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        List<Throwable> unexpected = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final UUID jobId = jobIds.get(i);
            futures.add(pool.submit(() -> {
                TenantContextHolder.setContext(TenantContext.of(tenantId, UUID.randomUUID(), TenantRole.OWNER));
                try {
                    ready.countDown();
                    go.await();
                    creditService.reserveCredits(tenantId, jobId, cost);
                    ok.incrementAndGet();
                } catch (KidsToonException e) {
                    if (e.getErrorCode() == ErrorCode.INSUFFICIENT_CREDITS) {
                        insufficient.incrementAndGet();
                    } else {
                        unexpected.add(e);
                    }
                } catch (Throwable t) {
                    unexpected.add(t);
                } finally {
                    TenantContextHolder.clear();
                }
            }));
        }
        assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        for (Future<?> f : futures) {
            f.get(120, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertThat(unexpected).as("unexpected failures").isEmpty();
        assertThat(ok.get()).isEqualTo((int) expectedSuccesses);
        assertThat(ok.get() + insufficient.get()).isEqualTo(threads);

        long balance = creditService.getBalance(tenantId);
        assertThat(balance).isGreaterThanOrEqualTo(0L).isEqualTo(initialBalance - expectedSuccesses * cost);

        Long ledgerSum = jdbc.queryForObject("SELECT COALESCE(SUM(delta),0) FROM credit_ledger WHERE tenant_id = ?", Long.class, tenantId);
        Long reserveRows = jdbc.queryForObject(
                "SELECT count(*) FROM credit_ledger WHERE tenant_id = ? AND reason = 'JOB_RESERVE'", Long.class, tenantId);
        Long lifetimeSpent = jdbc.queryForObject("SELECT lifetime_spent FROM credit_account WHERE tenant_id = ?", Long.class, tenantId);
        Long minBalanceAfter = jdbc.queryForObject("SELECT MIN(balance_after) FROM credit_ledger WHERE tenant_id = ?", Long.class, tenantId);

        assertThat(ledgerSum).isEqualTo(balance);
        assertThat(reserveRows).isEqualTo(expectedSuccesses);
        assertThat(lifetimeSpent).isEqualTo(expectedSuccesses * cost);
        assertThat(minBalanceAfter).isGreaterThanOrEqualTo(0L);
    }
}
