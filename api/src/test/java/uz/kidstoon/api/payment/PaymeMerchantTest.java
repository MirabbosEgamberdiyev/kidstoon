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
import uz.kidstoon.api.payment.payme.PaymeMerchantService;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymeMerchantTest {

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @Mock
    private CreditService creditService;

    @Spy
    private PaymentProperties paymentProperties = new PaymentProperties();

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private PaymeMerchantService paymeService;

    private String validAuthHeader;
    private UUID orderId;
    private PaymentOrder order;
    private Tenant tenant;

    @BeforeEach
    void setUp() {
        paymentProperties.getPayme().setSecretKey("test_secret_key_123");
        validAuthHeader = "Basic " + Base64.getEncoder().encodeToString("Paycom:test_secret_key_123".getBytes(StandardCharsets.UTF_8));

        tenant = Tenant.builder().name("Cartoon Studio").build();
        tenant.setId(UUID.randomUUID());

        orderId = UUID.randomUUID();
        order = PaymentOrder.builder()
                .tenant(tenant)
                .amount(new BigDecimal("150000.00")) // 150,000 UZS = 15,000,000 tiyin
                .currency("UZS")
                .creditsAmount(300L)
                .status(PaymentOrderStatus.PENDING)
                .state(0)
                .build();
        order.setId(orderId);
        order.setCreatedAt(java.time.Instant.now());
    }

    @Test
    @DisplayName("Should reject request with invalid Basic Auth")
    void shouldRejectInvalidAuth() {
        String invalidAuth = "Basic " + Base64.getEncoder().encodeToString("Paycom:wrong_secret".getBytes(StandardCharsets.UTF_8));
        String body = "{\"method\":\"CheckPerformTransaction\",\"id\":1}";

        Map<String, Object> resp = paymeService.handleRequest(body, invalidAuth);

        assertThat(resp).containsKey("error");
        Map<?, ?> error = (Map<?, ?>) resp.get("error");
        assertThat(error.get("code")).isEqualTo(PaymeMerchantService.ERROR_INSUFFICIENT_PRIVILEGE);
    }

    @Test
    @DisplayName("CheckPerformTransaction should return allow:true when order is pending and amount matches")
    void testCheckPerformTransactionSuccess() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String body = String.format(
                "{\"method\":\"CheckPerformTransaction\",\"id\":1,\"params\":{\"amount\":15000000,\"account\":{\"order_id\":\"%s\"}}}",
                orderId
        );

        Map<String, Object> resp = paymeService.handleRequest(body, validAuthHeader);

        assertThat(resp).containsKey("result");
        Map<?, ?> result = (Map<?, ?>) resp.get("result");
        assertThat(result.get("allow")).isEqualTo(true);
    }

    @Test
    @DisplayName("CheckPerformTransaction should return ERROR_WRONG_AMOUNT if amount does not match")
    void testCheckPerformTransactionWrongAmount() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String body = String.format(
                "{\"method\":\"CheckPerformTransaction\",\"id\":1,\"params\":{\"amount\":10000000,\"account\":{\"order_id\":\"%s\"}}}",
                orderId
        );

        Map<String, Object> resp = paymeService.handleRequest(body, validAuthHeader);

        assertThat(resp).containsKey("error");
        Map<?, ?> error = (Map<?, ?>) resp.get("error");
        assertThat(error.get("code")).isEqualTo(PaymeMerchantService.ERROR_WRONG_AMOUNT);
    }

    @Test
    @DisplayName("CreateTransaction sets state to 1 and returns transaction details")
    void testCreateTransactionSuccess() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String body = String.format(
                "{\"method\":\"CreateTransaction\",\"id\":2,\"params\":{\"id\":\"payme_trans_999\",\"time\":1612345678000,\"amount\":15000000,\"account\":{\"order_id\":\"%s\"}}}",
                orderId
        );

        Map<String, Object> resp = paymeService.handleRequest(body, validAuthHeader);

        assertThat(resp).containsKey("result");
        Map<?, ?> result = (Map<?, ?>) resp.get("result");
        assertThat(result.get("state")).isEqualTo(1);
        assertThat(result.get("transaction")).isEqualTo(orderId.toString());
        assertThat(order.getState()).isEqualTo(1);
        assertThat(order.getExternalTransactionId()).isEqualTo("payme_trans_999");
    }

    @Test
    @DisplayName("PerformTransaction sets state to 2 and grants credits to tenant")
    void testPerformTransactionSuccess() {
        order.setState(1);
        order.setExternalTransactionId("payme_trans_999");
        when(paymentOrderRepository.findByProviderAndExternalTransactionId(PaymentProviderType.PAYME, "payme_trans_999"))
                .thenReturn(Optional.of(order));

        String body = "{\"method\":\"PerformTransaction\",\"id\":3,\"params\":{\"id\":\"payme_trans_999\"}}";

        Map<String, Object> resp = paymeService.handleRequest(body, validAuthHeader);

        assertThat(resp).containsKey("result");
        Map<?, ?> result = (Map<?, ?>) resp.get("result");
        assertThat(result.get("state")).isEqualTo(2);
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.PERFORMED);

        verify(creditService).grantCredits(
                eq(tenant.getId()),
                eq(300L),
                any(),
                any(),
                eq(order.getId())
        );
    }

    @Test
    @DisplayName("CancelTransaction transitions state to -1")
    void testCancelTransactionSuccess() {
        order.setState(1);
        order.setExternalTransactionId("payme_trans_999");
        when(paymentOrderRepository.findByProviderAndExternalTransactionId(PaymentProviderType.PAYME, "payme_trans_999"))
                .thenReturn(Optional.of(order));

        String body = "{\"method\":\"CancelTransaction\",\"id\":4,\"params\":{\"id\":\"payme_trans_999\",\"reason\":1}}";

        Map<String, Object> resp = paymeService.handleRequest(body, validAuthHeader);

        assertThat(resp).containsKey("result");
        Map<?, ?> result = (Map<?, ?>) resp.get("result");
        assertThat(result.get("state")).isEqualTo(-1);
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.CANCELLED);
    }
}
