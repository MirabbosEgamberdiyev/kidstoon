package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import uz.kidstoon.api.dto.BillingDtos.PaymentOrderDto;
import uz.kidstoon.api.dto.BillingDtos.RevenueReportResponse;
import uz.kidstoon.api.dto.BillingDtos.StaffCreditAdjustmentRequest;
import uz.kidstoon.api.dto.BillingDtos.StaffRefundRequest;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.StaffAuditLog;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.StaffAuditLogRepository;
import uz.kidstoon.domain.repository.StaffUserRepository;
import uz.kidstoon.domain.repository.TenantRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffBillingControllerTest {

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private StaffUserRepository staffUserRepository;

    @Mock
    private StaffAuditLogRepository staffAuditLogRepository;

    @Mock
    private CreditService creditService;

    @InjectMocks
    private StaffBillingController controller;

    private UUID tenantId;
    private Tenant tenant;
    private StaffUser staffUser;
    private UserPrincipal staffPrincipal;
    private MockHttpServletRequest servletRequest;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        tenant = Tenant.builder().name("Animation Studio").build();
        tenant.setId(tenantId);

        staffUser = StaffUser.builder()
                .email("admin@kidstoon.uz")
                .displayName("Super Admin")
                .role(StaffRole.SUPERADMIN)
                .status(StaffUserStatus.ACTIVE)
                .build();
        staffUser.setId(UUID.randomUUID());

        staffPrincipal = new UserPrincipal(staffUser);

        servletRequest = new MockHttpServletRequest();
        servletRequest.setRemoteAddr("10.0.0.1");
    }

    @Test
    @DisplayName("adjustCredits performs credit adjustment and saves staff audit log")
    void testAdjustCreditsSuccess() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(staffUserRepository.findById(staffUser.getId())).thenReturn(Optional.of(staffUser));

        StaffCreditAdjustmentRequest req = new StaffCreditAdjustmentRequest(tenantId, 500L, "Promotional compensation for outage");

        ResponseEntity<PaymentOrderDto> response = controller.adjustCredits(req, staffPrincipal, servletRequest);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        verify(creditService).grantCredits(eq(tenantId), eq(500L), any(), any(), any());
        verify(staffAuditLogRepository).save(any(StaffAuditLog.class));
    }

    @Test
    @DisplayName("adjustCredits requires mandatory audit reason")
    void testAdjustCreditsRequiresReason() {
        StaffCreditAdjustmentRequest req = new StaffCreditAdjustmentRequest(tenantId, 500L, "");

        assertThatThrownBy(() -> controller.adjustCredits(req, staffPrincipal, servletRequest))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("refundPayment cancels order and logs staff audit log")
    void testRefundPaymentSuccess() {
        UUID orderId = UUID.randomUUID();
        PaymentOrder order = PaymentOrder.builder()
                .tenant(tenant)
                .provider(PaymentProviderType.PAYME)
                .amount(new BigDecimal("150000.00"))
                .status(PaymentOrderStatus.PERFORMED)
                .build();
        order.setId(orderId);

        when(paymentOrderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(staffUserRepository.findById(staffUser.getId())).thenReturn(Optional.of(staffUser));

        StaffRefundRequest req = new StaffRefundRequest("Customer request due to mistake");

        ResponseEntity<PaymentOrderDto> response = controller.refundPayment(orderId, req, staffPrincipal, servletRequest);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(order.getStatus()).isEqualTo(PaymentOrderStatus.CANCELLED);
        verify(staffAuditLogRepository).save(any(StaffAuditLog.class));
    }

    @Test
    @DisplayName("getRevenueReport aggregates UZS and USD figures")
    void testGetRevenueReport() {
        PaymentOrder o1 = PaymentOrder.builder()
                .amount(new BigDecimal("150000"))
                .currency("UZS")
                .creditsAmount(300L)
                .status(PaymentOrderStatus.PERFORMED)
                .build();
        PaymentOrder o2 = PaymentOrder.builder()
                .amount(new BigDecimal("45.00"))
                .currency("USD")
                .creditsAmount(1000L)
                .status(PaymentOrderStatus.PERFORMED)
                .build();

        when(paymentOrderRepository.findAll()).thenReturn(List.of(o1, o2));

        ResponseEntity<RevenueReportResponse> response = controller.getRevenueReport();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTotalUzs()).isEqualByComparingTo("150000");
        assertThat(response.getBody().getTotalUsd()).isEqualByComparingTo("45.00");
        assertThat(response.getBody().getTotalCreditsPurchased()).isEqualTo(1300L);
        assertThat(response.getBody().getSuccessfulOrdersCount()).isEqualTo(2L);
    }
}
