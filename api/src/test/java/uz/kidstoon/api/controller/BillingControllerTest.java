package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.ResponseEntity;
import uz.kidstoon.api.dto.BillingDtos.CreditQuoteRequest;
import uz.kidstoon.api.dto.BillingDtos.CreditQuoteResponse;
import uz.kidstoon.api.dto.BillingDtos.PlanResponse;
import uz.kidstoon.common.enums.PlanCode;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.PricingEngine;
import uz.kidstoon.domain.entity.Plan;
import uz.kidstoon.domain.repository.CreditLedgerRepository;
import uz.kidstoon.domain.repository.PlanRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class BillingControllerTest {

    private PlanRepository planRepository;
    private CreditService creditService;
    private CreditLedgerRepository creditLedgerRepository;
    private PricingEngine pricingEngine;
    private uz.kidstoon.domain.repository.PaymentOrderRepository paymentOrderRepository;
    private uz.kidstoon.domain.repository.InvoiceRepository invoiceRepository;
    private uz.kidstoon.domain.billing.InvoiceService invoiceService;
    private uz.kidstoon.api.payment.config.PaymentProperties paymentProperties;
    private uz.kidstoon.domain.repository.TenantRepository tenantRepository;
    private uz.kidstoon.domain.repository.UserAccountRepository userAccountRepository;
    private BillingController controller;

    @BeforeEach
    void setUp() {
        planRepository = Mockito.mock(PlanRepository.class);
        creditService = Mockito.mock(CreditService.class);
        creditLedgerRepository = Mockito.mock(CreditLedgerRepository.class);
        pricingEngine = new PricingEngine();
        paymentOrderRepository = Mockito.mock(uz.kidstoon.domain.repository.PaymentOrderRepository.class);
        invoiceRepository = Mockito.mock(uz.kidstoon.domain.repository.InvoiceRepository.class);
        invoiceService = Mockito.mock(uz.kidstoon.domain.billing.InvoiceService.class);
        paymentProperties = new uz.kidstoon.api.payment.config.PaymentProperties();
        tenantRepository = Mockito.mock(uz.kidstoon.domain.repository.TenantRepository.class);
        userAccountRepository = Mockito.mock(uz.kidstoon.domain.repository.UserAccountRepository.class);

        controller = new BillingController(
                planRepository,
                creditService,
                creditLedgerRepository,
                pricingEngine,
                paymentOrderRepository,
                invoiceRepository,
                invoiceService,
                paymentProperties,
                tenantRepository,
                userAccountRepository
        );
    }

    @Test
    @DisplayName("listPlans returns mapped active plans")
    void testListPlans() {
        Plan plan = Plan.builder()
                .code(PlanCode.CREATOR)
                .nameUz("Ijodkor")
                .nameRu("Создатель")
                .nameEn("Creator")
                .monthlyPriceUzs(new BigDecimal("150000"))
                .monthlyPriceUsd(new BigDecimal("15.00"))
                .monthlyCredits(300L)
                .maxChannels(3)
                .maxParallelJobs(2)
                .maxVideoSeconds(180)
                .allowedFormats(List.of("YOUTUBE_16_9", "SHORTS_9_16"))
                .priority(5)
                .active(true)
                .build();
        plan.setId(UUID.randomUUID());

        when(planRepository.findByActiveTrueOrderByPriorityAsc()).thenReturn(List.of(plan));

        ResponseEntity<List<PlanResponse>> response = controller.listPlans();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().get(0).getCode()).isEqualTo(PlanCode.CREATOR);
        assertThat(response.getBody().get(0).getMonthlyCredits()).isEqualTo(300L);
    }

    @Test
    @DisplayName("calculateQuote returns calculation breakdown")
    void testCalculateQuote() {
        CreditQuoteRequest req = new CreditQuoteRequest();
        req.setDurationSec(60);
        req.setFormats(List.of("YOUTUBE_16_9"));
        req.setLanguages(List.of("uz"));
        req.setQualityMode("STANDARD");

        ResponseEntity<CreditQuoteResponse> response = controller.calculateQuote(req);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTotalCredits()).isEqualTo(10L);
        assertThat(response.getBody().getBaseCredits()).isEqualTo(10L);
    }
}
