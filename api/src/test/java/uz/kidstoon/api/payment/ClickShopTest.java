package uz.kidstoon.api.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.api.payment.click.ClickShopService;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClickShopTest {

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @Mock
    private CreditService creditService;

    @Spy
    private PaymentProperties paymentProperties = new PaymentProperties();

    @InjectMocks
    private ClickShopService clickShopService;

    private UUID orderId;
    private PaymentOrder order;
    private Tenant tenant;
    private String secretKey = "click_secret_abc123";

    @BeforeEach
    void setUp() {
        paymentProperties.getClick().setSecretKey(secretKey);

        tenant = Tenant.builder().name("Animation World").build();
        tenant.setId(UUID.randomUUID());

        orderId = UUID.randomUUID();
        order = PaymentOrder.builder()
                .tenant(tenant)
                .amount(new BigDecimal("150000.00"))
                .currency("UZS")
                .creditsAmount(300L)
                .status(PaymentOrderStatus.PENDING)
                .state(0)
                .build();
        order.setId(orderId);
        order.setCreatedAt(java.time.Instant.now());
    }

    @Test
    @DisplayName("Prepare with valid signature returns error 0 and merchant_prepare_id")
    void testPrepareSuccess() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String clickTransId = "888123";
        String serviceId = "555";
        String merchantTransId = orderId.toString();
        String amount = "150000.00";
        String action = "0";
        String signTime = "2026-11-23 12:00:00";

        String signString = clickShopService.md5(clickTransId + serviceId + secretKey + merchantTransId + amount + action + signTime);

        Map<String, String> params = new HashMap<>();
        params.put("click_trans_id", clickTransId);
        params.put("service_id", serviceId);
        params.put("merchant_trans_id", merchantTransId);
        params.put("amount", amount);
        params.put("action", action);
        params.put("sign_time", signTime);
        params.put("sign_string", signString);

        Map<String, Object> resp = clickShopService.handlePrepare(params);

        assertThat(resp.get("error")).isEqualTo(0);
        assertThat(resp).containsKey("merchant_prepare_id");
        assertThat(order.getState()).isEqualTo(1);
    }

    @Test
    @DisplayName("Prepare with corrupted signature returns error -1")
    void testPrepareSignatureFailure() {
        Map<String, String> params = new HashMap<>();
        params.put("click_trans_id", "888123");
        params.put("service_id", "555");
        params.put("merchant_trans_id", orderId.toString());
        params.put("amount", "150000.00");
        params.put("action", "0");
        params.put("sign_time", "2026-11-23 12:00:00");
        params.put("sign_string", "bad_md5_hash");

        Map<String, Object> resp = clickShopService.handlePrepare(params);

        assertThat(resp.get("error")).isEqualTo(ClickShopService.ERROR_SIGN_CHECK_FAILED);
    }

    @Test
    @DisplayName("Complete with valid signature marks order performed and grants credits")
    void testCompleteSuccess() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String clickTransId = "888123";
        String serviceId = "555";
        String merchantTransId = orderId.toString();
        String merchantPrepareId = "12345";
        String amount = "150000.00";
        String action = "1";
        String signTime = "2026-11-23 12:05:00";
        String error = "0";

        String signString = clickShopService.md5(clickTransId + serviceId + secretKey + merchantTransId + merchantPrepareId + amount + action + signTime);

        Map<String, String> params = new HashMap<>();
        params.put("click_trans_id", clickTransId);
        params.put("service_id", serviceId);
        params.put("merchant_trans_id", merchantTransId);
        params.put("merchant_prepare_id", merchantPrepareId);
        params.put("amount", amount);
        params.put("action", action);
        params.put("sign_time", signTime);
        params.put("sign_string", signString);
        params.put("error", error);

        Map<String, Object> resp = clickShopService.handleComplete(params);

        assertThat(resp.get("error")).isEqualTo(0);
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
    @DisplayName("P1-8: Complete must NOT resurrect a CANCELLED order or grant credits")
    void testCompleteCancelledOrderRejected() {
        order.setStatus(PaymentOrderStatus.CANCELLED);
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String clickTransId = "888124";
        String serviceId = "555";
        String merchantTransId = orderId.toString();
        String merchantPrepareId = "12345";
        String amount = "150000.00";
        String action = "1";
        String signTime = "2026-11-23 12:10:00";
        String signString = clickShopService.md5(clickTransId + serviceId + secretKey + merchantTransId + merchantPrepareId + amount + action + signTime);

        Map<String, String> params = new HashMap<>();
        params.put("click_trans_id", clickTransId);
        params.put("service_id", serviceId);
        params.put("merchant_trans_id", merchantTransId);
        params.put("merchant_prepare_id", merchantPrepareId);
        params.put("amount", amount);
        params.put("action", action);
        params.put("sign_time", signTime);
        params.put("sign_string", signString);
        params.put("error", "0");

        Map<String, Object> resp = clickShopService.handleComplete(params);

        assertThat(resp.get("error")).isEqualTo(ClickShopService.ERROR_TRANSACTION_CANCELLED);
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.CANCELLED);
        org.mockito.Mockito.verifyNoInteractions(creditService);
    }

    @Test
    @DisplayName("P1-8: Complete rejects mismatched amount before marking order PERFORMED")
    void testCompleteWrongAmountRejected() {
        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));

        String clickTransId = "888125";
        String serviceId = "555";
        String merchantTransId = orderId.toString();
        String merchantPrepareId = "12345";
        String amount = "100.00";
        String action = "1";
        String signTime = "2026-11-23 12:10:00";
        String signString = clickShopService.md5(clickTransId + serviceId + secretKey + merchantTransId + merchantPrepareId + amount + action + signTime);

        Map<String, String> params = new HashMap<>();
        params.put("click_trans_id", clickTransId);
        params.put("service_id", serviceId);
        params.put("merchant_trans_id", merchantTransId);
        params.put("merchant_prepare_id", merchantPrepareId);
        params.put("amount", amount);
        params.put("action", action);
        params.put("sign_time", signTime);
        params.put("sign_string", signString);
        params.put("error", "0");

        Map<String, Object> resp = clickShopService.handleComplete(params);

        assertThat(resp.get("error")).isEqualTo(ClickShopService.ERROR_INCORRECT_AMOUNT);
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.PENDING);
        org.mockito.Mockito.verifyNoInteractions(creditService);
    }
}
