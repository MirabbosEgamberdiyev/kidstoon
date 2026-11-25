package uz.kidstoon.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.api.payment.stripe.StripePaymentService;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.storage.service.StorageService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PaymentWebhookSecurityMockMvcIT {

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
    private MockMvc mockMvc;

    @Autowired
    private PaymentProperties paymentProperties;

    @Autowired
    private StripePaymentService stripePaymentService;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private PaymentOrderRepository paymentOrderRepository;

    @Autowired
    private CreditService creditService;

    @Test
    @DisplayName("P0-4: Non-webhook /api/v1/payments/** routes require authentication instead of permitAll")
    void nonWebhookPaymentRoutesRequireAuthentication() throws Exception {
        int unauthStatus = mockMvc.perform(get("/api/v1/payments/internal-status")
                        .header("X-Forwarded-For", "10.99.1.1"))
                .andReturn().getResponse().getStatus();
        assertThat(unauthStatus).isIn(401, 403);

        int subPathStatus = mockMvc.perform(post("/api/v1/payments/payme/extra")
                        .header("X-Forwarded-For", "10.99.1.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getStatus();
        assertThat(subPathStatus).isIn(401, 403);
    }

    @Test
    @DisplayName("P0-4 & P1-8: Explicit payment webhook endpoints remain reachable and fail closed on invalid auth/signature")
    void explicitWebhookEndpointsFailClosedOnInvalidCredentials() throws Exception {
        // Payme wrong auth -> JSON-RPC -32504
        mockMvc.perform(post("/api/v1/payments/payme")
                        .header("X-Forwarded-For", "10.99.2.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CheckPerformTransaction\",\"id\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32504));

        // Click complete bad signature -> error -1
        mockMvc.perform(post("/api/v1/payments/click/complete")
                        .header("X-Forwarded-For", "10.99.2.2")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("click_trans_id", "123")
                        .param("service_id", "555")
                        .param("merchant_trans_id", "00000000-0000-0000-0000-000000000001")
                        .param("merchant_prepare_id", "1")
                        .param("amount", "1000")
                        .param("action", "1")
                        .param("sign_time", "2026-11-25 12:00:00")
                        .param("sign_string", "bad_signature"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(-1));

        // Stripe stale timestamp -> 400
        String payload = "{\"id\":\"evt_stale\",\"type\":\"invoice.payment_failed\"}";
        String staleSig = stripePaymentService.computeSignature(
                payload,
                String.valueOf(Instant.now().minusSeconds(600).getEpochSecond()),
                paymentProperties.getStripe().getWebhookSecret()
        );
        mockMvc.perform(post("/api/v1/payments/stripe/webhook")
                        .header("X-Forwarded-For", "10.99.2.3")
                        .header("Stripe-Signature", staleSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("P1-8: Payme PerformTransaction -> CancelTransaction revokes credits in real Postgres")
    void paymeCancelAfterPerformRevokesGrantedCreditsInDatabase() throws Exception {
        Tenant tenant = tenantRepository.save(Tenant.builder()
                .name("Payme E2E Tenant " + UUID.randomUUID().toString().substring(0, 6))
                .planId("free")
                .status(TenantStatus.ACTIVE)
                .build());
        creditService.grantCredits(tenant.getId(), 30L, CreditLedgerReason.PLAN_GRANT, "Initial", null);

        PaymentOrder order = paymentOrderRepository.save(PaymentOrder.builder()
                .tenant(tenant)
                .provider(PaymentProviderType.PAYME)
                .idempotencyKey("idem-" + UUID.randomUUID())
                .orderType("CREDIT_PACK")
                .amount(new BigDecimal("150000.00"))
                .currency("UZS")
                .creditsAmount(300L)
                .status(PaymentOrderStatus.PENDING)
                .state(0)
                .build());

        String paymeAuth = "Basic " + Base64.getEncoder().encodeToString(
                ("Paycom:" + paymentProperties.getPayme().getSecretKey()).getBytes(StandardCharsets.UTF_8)
        );
        String extId = "payme_e2e_" + UUID.randomUUID().toString().substring(0, 8);

        mockMvc.perform(post("/api/v1/payments/payme")
                        .header("X-Forwarded-For", "10.99.3.1")
                        .header("Authorization", paymeAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                "{\"method\":\"CreateTransaction\",\"id\":1,\"params\":{\"id\":\"%s\",\"time\":%d,\"amount\":15000000,\"account\":{\"order_id\":\"%s\"}}}",
                                extId, Instant.now().toEpochMilli(), order.getId()
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.state").value(1));

        mockMvc.perform(post("/api/v1/payments/payme")
                        .header("X-Forwarded-For", "10.99.3.2")
                        .header("Authorization", paymeAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                "{\"method\":\"PerformTransaction\",\"id\":2,\"params\":{\"id\":\"%s\"}}",
                                extId
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.state").value(2));

        assertThat(creditService.getBalance(tenant.getId())).isEqualTo(330L);

        mockMvc.perform(post("/api/v1/payments/payme")
                        .header("X-Forwarded-For", "10.99.3.3")
                        .header("Authorization", paymeAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                "{\"method\":\"CancelTransaction\",\"id\":3,\"params\":{\"id\":\"%s\",\"reason\":5}}",
                                extId
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.state").value(-2));

        assertThat(creditService.getBalance(tenant.getId())).isEqualTo(30L);
        PaymentOrder updated = paymentOrderRepository.findById(order.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PaymentOrderStatus.CANCELLED);
    }
}
