package uz.kidstoon.api.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.api.payment.stripe.StripePaymentService;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripePaymentTest {

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @Mock
    private CreditService creditService;

    @Spy
    private PaymentProperties paymentProperties = new PaymentProperties();

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private StripePaymentService stripePaymentService;

    private String webhookSecret = "whsec_test_secret_12345";
    private UUID orderId;
    private PaymentOrder order;
    private Tenant tenant;

    @BeforeEach
    void setUp() {
        paymentProperties.getStripe().setWebhookSecret(webhookSecret);

        tenant = Tenant.builder().name("Global Cartoons").build();
        tenant.setId(UUID.randomUUID());

        orderId = UUID.randomUUID();
        order = PaymentOrder.builder()
                .tenant(tenant)
                .amount(new BigDecimal("15.00"))
                .currency("USD")
                .creditsAmount(300L)
                .status(PaymentOrderStatus.PENDING)
                .state(0)
                .build();
        order.setId(orderId);
        order.setCreatedAt(java.time.Instant.now());
    }

    @Test
    @DisplayName("Should verify valid HMAC-SHA256 Stripe signature")
    void testValidSignature() {
        String payload = "{\"id\":\"evt_123\",\"type\":\"test\"}";
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String sigHeader = stripePaymentService.computeSignature(payload, timestamp, webhookSecret);

        boolean isValid = stripePaymentService.verifySignature(payload, sigHeader, webhookSecret);
        assertThat(isValid).isTrue();
    }

    @Test
    @DisplayName("P1-8: Should reject stale Stripe webhook timestamp beyond 300s tolerance")
    void testStaleTimestampRejected() {
        String payload = "{\"id\":\"evt_old\",\"type\":\"checkout.session.completed\"}";
        String staleTimestamp = String.valueOf(Instant.now().minusSeconds(600).getEpochSecond());
        String sigHeader = stripePaymentService.computeSignature(payload, staleTimestamp, webhookSecret);

        boolean isValid = stripePaymentService.verifySignature(payload, sigHeader, webhookSecret);
        assertThat(isValid).isFalse();
    }

    @Test
    @DisplayName("Should reject tampered payload or signature")
    void testInvalidSignature() {
        String payload = "{\"id\":\"evt_123\",\"type\":\"test\"}";
        String sigHeader = "t=1612345678,v1=bad_hash_value";

        boolean isValid = stripePaymentService.verifySignature(payload, sigHeader, webhookSecret);
        assertThat(isValid).isFalse();
    }

    @Test
    @DisplayName("checkout.session.completed event grants credits and completes order")
    void testCheckoutSessionCompleted() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String payload = String.format(
                "{\"id\":\"evt_checkout_123\",\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_test_session\",\"client_reference_id\":\"%s\"}}}",
                orderId
        );
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String sigHeader = stripePaymentService.computeSignature(payload, timestamp, webhookSecret);

        Map<String, Object> resp = stripePaymentService.handleWebhook(payload, sigHeader);

        assertThat(resp.get("received")).isEqualTo(true);
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.PERFORMED);
        assertThat(order.getProvider()).isEqualTo(PaymentProviderType.STRIPE);

        verify(creditService).grantCredits(
                eq(tenant.getId()),
                eq(300L),
                any(),
                any(),
                eq(order.getId())
        );
    }

    @Test
    @DisplayName("P1-8: checkout.session.completed must NOT resurrect a CANCELLED order")
    void testCheckoutSessionCompletedDoesNotResurrectCancelledOrder() {
        order.setStatus(PaymentOrderStatus.CANCELLED);
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String payload = String.format(
                "{\"id\":\"evt_checkout_456\",\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_cancelled\",\"client_reference_id\":\"%s\"}}}",
                orderId
        );
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String sigHeader = stripePaymentService.computeSignature(payload, timestamp, webhookSecret);

        stripePaymentService.handleWebhook(payload, sigHeader);

        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.CANCELLED);
        org.mockito.Mockito.verifyNoInteractions(creditService);
    }
}
