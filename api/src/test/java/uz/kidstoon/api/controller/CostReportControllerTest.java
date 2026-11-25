package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.*;
import uz.kidstoon.common.enums.PlanCode;
import uz.kidstoon.common.enums.SubscriptionStatus;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.repository.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CostReportControllerTest {

    @Mock
    private ApiCostLedgerRepository costLedgerRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private TenantBudgetGuardRepository budgetGuardRepository;

    @Mock
    private VideoJobRepository videoJobRepository;

    @Mock
    private PlanRepository planRepository;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    @InjectMocks
    private CostReportController costReportController;

    private UUID tenantId;
    private UUID jobId;
    private Tenant tenant;
    private VideoJob job;
    private Plan creatorPlan;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        jobId = UUID.randomUUID();

        tenant = Tenant.builder().name("Tashkent Cartoons").build();
        tenant.setId(tenantId);

        job = VideoJob.builder()
                .tenant(tenant)
                .topic("Smart Rabbit")
                .creditsCharged(10L) // 10 credits * $0.05 = $0.50 budget
                .costUsd(new BigDecimal("0.7500")) // Cost overrun: $0.75 > $0.50
                .build();
        job.setId(jobId);

        creatorPlan = Plan.builder()
                .code(PlanCode.CREATOR)
                .nameEn("Creator Plan")
                .nameUz("Ijodkor tarifi")
                .nameRu("Тариф Создатель")
                .monthlyPriceUsd(new BigDecimal("29.00"))
                .monthlyCredits(250L)
                .active(true)
                .build();
        creatorPlan.setId(UUID.randomUUID());
    }

    @Test
    @DisplayName("Should return aggregated provider cost summary")
    void testGetCostSummary() {
        ApiCostLedger l1 = ApiCostLedger.builder()
                .provider("OPENAI")
                .operation("LLM_SCRIPT_GENERATION")
                .costUsd(new BigDecimal("0.0200"))
                .units(1000)
                .at(Instant.now())
                .build();
        ApiCostLedger l2 = ApiCostLedger.builder()
                .provider("SUNO")
                .operation("MUSIC_SYNTHESIS")
                .costUsd(new BigDecimal("0.0800"))
                .units(1)
                .at(Instant.now())
                .build();

        when(costLedgerRepository.findAll()).thenReturn(List.of(l1, l2));

        ResponseEntity<CostSummaryResponse> response = costReportController.getCostSummary();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        CostSummaryResponse body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getTotalCostUsd()).isEqualByComparingTo("0.1000");
        assertThat(body.getLlmCostUsd()).isEqualByComparingTo("0.0200");
        assertThat(body.getMusicCostUsd()).isEqualByComparingTo("0.0800");
        assertThat(body.getTotalCalls()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should return tenant cost summaries with budget status")
    void testListTenantCostSummaries() {
        ApiCostLedger ledger = ApiCostLedger.builder()
                .tenant(tenant)
                .costUsd(new BigDecimal("1.5000"))
                .at(Instant.now())
                .build();

        TenantBudgetGuard guard = TenantBudgetGuard.builder()
                .tenant(tenant)
                .dailyBudgetUsd(new BigDecimal("20.0000"))
                .monthlyBudgetUsd(new BigDecimal("500.0000"))
                .currentDaySpentUsd(new BigDecimal("1.5000"))
                .build();

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(costLedgerRepository.findByTenantId(tenantId)).thenReturn(List.of(ledger));
        when(budgetGuardRepository.findByTenantId(tenantId)).thenReturn(Optional.of(guard));
        when(videoJobRepository.findByTenantId(eq(tenantId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(job)));

        ResponseEntity<List<TenantCostSummaryResponse>> response = costReportController.listTenantCostSummaries();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        List<TenantCostSummaryResponse> list = response.getBody();
        assertThat(list).hasSize(1);
        TenantCostSummaryResponse summary = list.get(0);
        assertThat(summary.getTenantId()).isEqualTo(tenantId);
        assertThat(summary.getTotalSpendUsd()).isEqualByComparingTo("1.5000");
        assertThat(summary.getTotalSpendUzs()).isEqualByComparingTo("19200.0000"); // 1.5 * 12800
        assertThat(summary.isDailyBudgetExceeded()).isFalse();
    }

    @Test
    @DisplayName("Should calculate plan gross margins based on subscription revenue and provider spend")
    void testGetPlanMargins() {
        Subscription sub = Subscription.builder()
                .tenant(tenant)
                .plan(creatorPlan)
                .status(SubscriptionStatus.ACTIVE)
                .build();

        ApiCostLedger ledger = ApiCostLedger.builder()
                .tenant(tenant)
                .costUsd(new BigDecimal("9.0000"))
                .build();

        when(planRepository.findByActiveTrueOrderByPriorityAsc()).thenReturn(List.of(creatorPlan));
        when(subscriptionRepository.findByPlanIdAndStatus(creatorPlan.getId(), SubscriptionStatus.ACTIVE))
                .thenReturn(List.of(sub));
        when(costLedgerRepository.findByTenantId(tenantId)).thenReturn(List.of(ledger));

        ResponseEntity<List<PlanMarginResponse>> response = costReportController.getPlanMargins();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        List<PlanMarginResponse> margins = response.getBody();
        assertThat(margins).hasSize(1);

        PlanMarginResponse report = margins.get(0);
        assertThat(report.getPlanCode()).isEqualTo(PlanCode.CREATOR);
        assertThat(report.getTotalTenants()).isEqualTo(1L);
        assertThat(report.getSubscriptionRevenueUsd()).isEqualByComparingTo("29.00");
        assertThat(report.getProviderSpendUsd()).isEqualByComparingTo("9.0000");
        assertThat(report.getGrossMarginUsd()).isEqualByComparingTo("20.0000"); // 29 - 9 = 20
        assertThat(report.getGrossMarginPercentage()).isGreaterThan(68.0); // (20 / 29) * 100 ~ 68.96%
    }

    @Test
    @DisplayName("Should alert when job provider cost exceeds credits charged value")
    void testGetCostOverrunAlerts() {
        when(videoJobRepository.findAll()).thenReturn(List.of(job));

        ResponseEntity<List<CostOverrunAlertResponse>> response = costReportController.getCostOverrunAlerts();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        List<CostOverrunAlertResponse> alerts = response.getBody();
        assertThat(alerts).hasSize(1);

        CostOverrunAlertResponse alert = alerts.get(0);
        assertThat(alert.getJobId()).isEqualTo(jobId);
        assertThat(alert.getCreditsCharged()).isEqualTo(10L);
        assertThat(alert.getCreditsChargedValueUsd()).isEqualByComparingTo("0.50"); // 10 * $0.05
        assertThat(alert.getActualCostUsd()).isEqualByComparingTo("0.7500");
        assertThat(alert.getOverrunUsd()).isEqualByComparingTo("0.2500");
    }
}
