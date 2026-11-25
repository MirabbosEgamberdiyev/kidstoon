package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.*;
import uz.kidstoon.common.enums.SubscriptionStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.domain.repository.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Slf4j
@Tag(name = "Cost Reports", description = "AI generative provider cost tracking, spend reports, plan margins, and budget alerts")
@RestController
@RequestMapping("/api/v1/cost-reports")
@Profile("!render")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_FINANCE')")
public class CostReportController {

    private final ApiCostLedgerRepository costLedgerRepository;
    private final TenantRepository tenantRepository;
    private final TenantBudgetGuardRepository budgetGuardRepository;
    private final VideoJobRepository videoJobRepository;
    private final PlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;

    private static final BigDecimal UZS_PER_USD = new BigDecimal("12800.00");
    private static final BigDecimal CREDIT_VALUE_USD = new BigDecimal("0.05");

    @Operation(summary = "Get aggregated cost summary across all external AI providers")
    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public ResponseEntity<CostSummaryResponse> getCostSummary() {
        List<ApiCostLedger> allEntries = costLedgerRepository.findAll();

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal llm = BigDecimal.ZERO;
        BigDecimal music = BigDecimal.ZERO;
        BigDecimal image = BigDecimal.ZERO;
        BigDecimal video = BigDecimal.ZERO;
        Map<String, BigDecimal> providerCosts = new HashMap<>();

        for (ApiCostLedger entry : allEntries) {
            BigDecimal c = entry.getCostUsd() != null ? entry.getCostUsd() : BigDecimal.ZERO;
            total = total.add(c);

            String p = entry.getProvider() != null ? entry.getProvider().toUpperCase() : "UNKNOWN";
            providerCosts.put(p, providerCosts.getOrDefault(p, BigDecimal.ZERO).add(c));

            String op = entry.getOperation() != null ? entry.getOperation().toUpperCase() : "";
            if (op.contains("SCRIPT") || op.contains("LLM")) {
                llm = llm.add(c);
            } else if (op.contains("MUSIC") || op.contains("AUDIO") || op.contains("VOCAL")) {
                music = music.add(c);
            } else if (op.contains("IMAGE") || op.contains("CHARACTER")) {
                image = image.add(c);
            } else if (op.contains("CLIP") || op.contains("VIDEO")) {
                video = video.add(c);
            }
        }

        CostSummaryResponse response = CostSummaryResponse.builder()
                .totalCostUsd(total)
                .llmCostUsd(llm)
                .musicCostUsd(music)
                .imageCostUsd(image)
                .videoCostUsd(video)
                .providerCosts(providerCosts)
                .totalCalls(allEntries.size())
                .build();

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get detailed itemized cost ledger for a specific video job")
    @GetMapping("/jobs/{jobId}")
    @Transactional(readOnly = true)
    public ResponseEntity<List<JobCostLedgerEntry>> getJobCostDetails(@PathVariable UUID jobId) {
        List<ApiCostLedger> entries = costLedgerRepository.findByJobId(jobId);
        List<JobCostLedgerEntry> dtoList = entries.stream().map(e -> JobCostLedgerEntry.builder()
                .id(e.getId())
                .provider(e.getProvider())
                .stage(e.getOperation())
                .modelOrEndpoint(e.getOperation())
                .tokensOrUnits(e.getUnits())
                .costUsd(e.getCostUsd())
                .createdAt(e.getAt())
                .build()
        ).toList();

        return ResponseEntity.ok(dtoList);
    }

    @Operation(summary = "Get provider spend and budget summary for all tenants")
    @GetMapping("/tenants")
    @Transactional(readOnly = true)
    public ResponseEntity<List<TenantCostSummaryResponse>> listTenantCostSummaries() {
        List<Tenant> tenants = tenantRepository.findAll();
        List<TenantCostSummaryResponse> summaries = tenants.stream()
                .map(this::buildTenantCostSummary)
                .toList();

        return ResponseEntity.ok(summaries);
    }

    @Operation(summary = "Get provider spend and budget status for a specific tenant")
    @GetMapping("/tenants/{tenantId}")
    @Transactional(readOnly = true)
    public ResponseEntity<TenantCostSummaryResponse> getTenantCostSummary(@PathVariable UUID tenantId) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        return ResponseEntity.ok(buildTenantCostSummary(tenant));
    }

    @Operation(summary = "Calculate gross margin and spend analysis per subscription plan")
    @GetMapping("/margins")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PlanMarginResponse>> getPlanMargins() {
        List<Plan> activePlans = planRepository.findByActiveTrueOrderByPriorityAsc();
        List<PlanMarginResponse> marginReports = new ArrayList<>();

        for (Plan plan : activePlans) {
            List<Subscription> subs = subscriptionRepository.findByPlanIdAndStatus(plan.getId(), SubscriptionStatus.ACTIVE);
            long totalTenants = subs.size();

            // Total revenue from plan subscriptions
            BigDecimal monthlyPrice = plan.getMonthlyPriceUsd() != null ? plan.getMonthlyPriceUsd() : BigDecimal.ZERO;
            BigDecimal revenueUsd = monthlyPrice.multiply(BigDecimal.valueOf(totalTenants));

            // Sum provider spend across all tenants subscribed to this plan
            BigDecimal providerSpendUsd = BigDecimal.ZERO;
            for (Subscription sub : subs) {
                if (sub.getTenant() != null) {
                    List<ApiCostLedger> entries = costLedgerRepository.findByTenantId(sub.getTenant().getId());
                    for (ApiCostLedger entry : entries) {
                        if (entry.getCostUsd() != null) {
                            providerSpendUsd = providerSpendUsd.add(entry.getCostUsd());
                        }
                    }
                }
            }

            BigDecimal grossMarginUsd = revenueUsd.subtract(providerSpendUsd);
            double marginPercentage = 0.0;
            if (revenueUsd.compareTo(BigDecimal.ZERO) > 0) {
                marginPercentage = grossMarginUsd.divide(revenueUsd, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100.00")).doubleValue();
            }

            marginReports.add(PlanMarginResponse.builder()
                    .planCode(plan.getCode())
                    .planName(plan.getNameEn())
                    .totalTenants(totalTenants)
                    .subscriptionRevenueUsd(revenueUsd)
                    .providerSpendUsd(providerSpendUsd)
                    .grossMarginUsd(grossMarginUsd)
                    .grossMarginPercentage(marginPercentage)
                    .build());
        }

        return ResponseEntity.ok(marginReports);
    }

    @Operation(summary = "Get all jobs where provider costs exceeded credits charged")
    @GetMapping("/alerts/overruns")
    @Transactional(readOnly = true)
    public ResponseEntity<List<CostOverrunAlertResponse>> getCostOverrunAlerts() {
        List<VideoJob> allJobs = videoJobRepository.findAll();
        List<CostOverrunAlertResponse> overruns = new ArrayList<>();

        for (VideoJob job : allJobs) {
            if (ProviderCostTracker.isJobCostOverrun(job)) {
                long credits = job.getCreditsCharged() != null ? job.getCreditsCharged() : 0L;
                BigDecimal creditValUsd = BigDecimal.valueOf(credits).multiply(CREDIT_VALUE_USD);
                BigDecimal actualCost = job.getCostUsd() != null ? job.getCostUsd() : BigDecimal.ZERO;
                BigDecimal diff = actualCost.subtract(creditValUsd);

                overruns.add(CostOverrunAlertResponse.builder()
                        .jobId(job.getId())
                        .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                        .topic(job.getTopic())
                        .creditsCharged(credits)
                        .creditsChargedValueUsd(creditValUsd)
                        .actualCostUsd(actualCost)
                        .overrunUsd(diff)
                        .recordedAt(job.getCreatedAt())
                        .build());
            }
        }

        return ResponseEntity.ok(overruns);
    }

    private TenantCostSummaryResponse buildTenantCostSummary(Tenant tenant) {
        List<ApiCostLedger> ledgerEntries = costLedgerRepository.findByTenantId(tenant.getId());

        BigDecimal spendUsd = BigDecimal.ZERO;
        for (ApiCostLedger entry : ledgerEntries) {
            if (entry.getCostUsd() != null) {
                spendUsd = spendUsd.add(entry.getCostUsd());
            }
        }
        BigDecimal spendUzs = spendUsd.multiply(UZS_PER_USD);

        TenantBudgetGuard guard = budgetGuardRepository.findByTenantId(tenant.getId()).orElse(null);
        BigDecimal dailyBudget = guard != null ? guard.getDailyBudgetUsd() : new BigDecimal("20.0000");
        BigDecimal monthlyBudget = guard != null ? guard.getMonthlyBudgetUsd() : new BigDecimal("500.0000");
        boolean dailyExceeded = guard != null && guard.isDailyBudgetExceeded(BigDecimal.ZERO);
        boolean monthlyExceeded = guard != null && guard.isMonthlyBudgetExceeded(BigDecimal.ZERO);

        return TenantCostSummaryResponse.builder()
                .tenantId(tenant.getId())
                .tenantName(tenant.getName())
                .totalSpendUsd(spendUsd)
                .totalSpendUzs(spendUzs)
                .totalCalls(ledgerEntries.size())
                .totalJobs(videoJobRepository.findByTenantId(tenant.getId(), org.springframework.data.domain.Pageable.unpaged()).getTotalElements())
                .dailyBudgetUsd(dailyBudget)
                .monthlyBudgetUsd(monthlyBudget)
                .dailyBudgetExceeded(dailyExceeded)
                .monthlyBudgetExceeded(monthlyExceeded)
                .build();
    }
}
