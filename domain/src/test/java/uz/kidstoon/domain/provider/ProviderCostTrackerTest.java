package uz.kidstoon.domain.provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.ProviderCallLog;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.TenantBudgetGuard;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.ProviderCallLogRepository;
import uz.kidstoon.domain.repository.TenantBudgetGuardRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderCostTrackerTest {

    @Mock
    private ProviderCallLogRepository callLogRepository;

    @Mock
    private TenantBudgetGuardRepository budgetGuardRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private VideoJobRepository videoJobRepository;

    @Mock
    private uz.kidstoon.domain.repository.ApiCostLedgerRepository apiCostLedgerRepository;

    @InjectMocks
    private ProviderCostTracker costTracker;

    private UUID tenantId;
    private UUID jobId;
    private Tenant tenant;
    private VideoJob job;
    private TenantBudgetGuard budgetGuard;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        jobId = UUID.randomUUID();

        tenant = Tenant.builder().name("Test Cartoon Studio").build();
        tenant.setId(tenantId);

        job = VideoJob.builder()
                .tenant(tenant)
                .topic("Cute Puppy")
                .costUsd(BigDecimal.ZERO)
                .build();
        job.setId(jobId);

        budgetGuard = TenantBudgetGuard.builder()
                .tenant(tenant)
                .dailyBudgetUsd(new BigDecimal("10.00"))
                .monthlyBudgetUsd(new BigDecimal("100.00"))
                .currentDaySpentUsd(new BigDecimal("9.50"))
                .currentMonthSpentUsd(new BigDecimal("40.00"))
                .build();
    }

    @Test
    @DisplayName("Should pass budget validation when within limits")
    void testValidateBudgetWithinLimit() {
        when(budgetGuardRepository.findByTenantId(tenantId)).thenReturn(Optional.of(budgetGuard));

        assertThatCode(() -> costTracker.validateBudget(tenantId, new BigDecimal("0.40")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should throw BUDGET_EXCEEDED when daily budget would be breached")
    void testValidateBudgetExceeded() {
        when(budgetGuardRepository.findByTenantId(tenantId)).thenReturn(Optional.of(budgetGuard));

        assertThatThrownBy(() -> costTracker.validateBudget(tenantId, new BigDecimal("1.00")))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Tenant daily budget exceeded");
    }

    @Test
    @DisplayName("P1-9: validateBudget must fail closed when tenantId is null instead of silently bypassing budget checks")
    void shouldFailClosedWhenValidateBudgetCalledWithNullTenantId() {
        assertThatThrownBy(() -> costTracker.validateBudget(null, new BigDecimal("0.05")))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("Should record provider call, update budget guard spend, and update job cost")
    void testRecordCallSuccess() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(videoJobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(budgetGuardRepository.findByTenantId(tenantId)).thenReturn(Optional.of(budgetGuard));
        when(callLogRepository.save(any(ProviderCallLog.class))).thenAnswer(i -> i.getArgument(0));

        ProviderCallLog log = costTracker.recordCall(
                tenantId,
                jobId,
                "IMAGE",
                "GOOGLE_IMAGEN_3",
                "GENERATE_IMAGE",
                0,
                0,
                1,
                850L,
                new BigDecimal("0.0300"),
                "SUCCESS",
                null
        );

        assertThat(log).isNotNull();
        assertThat(log.getCostUsd()).isEqualByComparingTo("0.0300");
        assertThat(log.getCostUzs()).isEqualByComparingTo("384.00"); // 0.03 * 12800

        verify(callLogRepository).save(any(ProviderCallLog.class));
        verify(budgetGuardRepository).save(budgetGuard);
        verify(videoJobRepository).save(job);
        verify(apiCostLedgerRepository).save(any(uz.kidstoon.domain.entity.ApiCostLedger.class));
        assertThat(job.getCostUsd()).isEqualByComparingTo("0.0300");
        assertThat(budgetGuard.getCurrentDaySpentUsd()).isEqualByComparingTo("9.5300");
    }

    @Test
    @DisplayName("Should detect job cost overrun when provider spend exceeds charged credits equivalent")
    void testDetectJobCostOverrun() {
        job.setCreditsCharged(10L); // 10 credits * $0.05 = $0.50 budget
        job.setCostUsd(new BigDecimal("0.4000"));

        assertThat(ProviderCostTracker.isJobCostOverrun(job)).isFalse();

        // Increment cost past $0.50
        job.setCostUsd(new BigDecimal("0.7500"));
        assertThat(ProviderCostTracker.isJobCostOverrun(job)).isTrue();
    }

    @Test
    @DisplayName("P1-9: recordCall resolves tenantId from TenantContextHolder and jobId from MDC when arguments are null")
    void shouldResolveTenantFromContextAndJobFromMdc() {
        uz.kidstoon.common.tenant.TenantContextHolder.setContext(
                uz.kidstoon.common.tenant.TenantContext.of(tenantId, UUID.randomUUID(), uz.kidstoon.common.enums.TenantRole.OWNER));
        org.slf4j.MDC.put("jobId", jobId.toString());
        try {
            when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
            when(videoJobRepository.findById(jobId)).thenReturn(Optional.of(job));
            when(budgetGuardRepository.findByTenantId(tenantId)).thenReturn(Optional.of(budgetGuard));
            when(callLogRepository.save(any(ProviderCallLog.class))).thenAnswer(i -> i.getArgument(0));

            ProviderCallLog entry = costTracker.recordCall(
                    null, null, "LLM", "GOOGLE_GEMINI", "GENERATE_SCRIPT",
                    100, 200, 1, 500L, new BigDecimal("0.0100"), "SUCCESS", null
            );

            assertThat(entry.getTenant()).isSameAs(tenant);
            assertThat(entry.getJob()).isSameAs(job);
            verify(videoJobRepository).save(job);
        } finally {
            org.slf4j.MDC.clear();
            uz.kidstoon.common.tenant.TenantContextHolder.clear();
        }
    }
}
