package uz.kidstoon.api.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.AccountDeletionRequest;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.AccountDeletionResponse;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.DataSubjectExportResponse;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.repository.*;
import uz.kidstoon.youtube.auth.GoogleOAuthService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComplianceControllerTest {

    @Mock
    private UserAccountRepository userRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private VideoJobRepository jobRepository;

    @Mock
    private YouTubeAccountRepository ytAccountRepository;

    @Mock
    private YouTubeChannelRepository channelRepository;

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @Mock
    private CreditLedgerRepository creditLedgerRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private GoogleOAuthService oAuthService;

    @InjectMocks
    private ComplianceController complianceController;

    private UUID userId;
    private UUID tenantId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        tenantId = UUID.randomUUID();
        TenantContextHolder.setContext(TenantContext.builder()
                .userId(userId)
                .tenantId(tenantId)
                .build());
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void exportUserData_ReturnsCompleteMachineReadablePackage() {
        UserAccount user = UserAccount.builder()
                .email("creator@kidstoon.uz")
                .displayName("Aziz Karimov")
                .locale("uz")
                .timezone("Asia/Tashkent")
                .ageConfirmed18Plus(true)
                .status(UserAccountStatus.ACTIVE)
                .build();
        user.setId(userId);

        Tenant tenant = Tenant.builder()
                .name("Aziz's Studio")
                .planId("pro")
                .country("UZ")
                .status(TenantStatus.ACTIVE)
                .build();
        tenant.setId(tenantId);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(ytAccountRepository.findByTenantId(tenantId)).thenReturn(List.of());
        when(jobRepository.findByTenantId(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(paymentOrderRepository.findByTenantIdOrderByCreatedAtDesc(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(creditLedgerRepository.findByTenantIdOrderByCreatedAtDesc(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(auditLogRepository.findByTenantIdOrderByAtDesc(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        ResponseEntity<DataSubjectExportResponse> response = complianceController.exportUserData();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getUserProfile().get("email")).isEqualTo("creator@kidstoon.uz");
        assertThat(response.getBody().getTenantDetails().get("name")).isEqualTo("Aziz's Studio");
    }

    @Test
    void deleteAccount_ValidConfirmation_AnonymizesUserAndPurgesTokens() {
        UserAccount user = UserAccount.builder()
                .email("creator@kidstoon.uz")
                .displayName("Aziz Karimov")
                .phone("+998901234567")
                .status(UserAccountStatus.ACTIVE)
                .build();
        user.setId(userId);

        Tenant tenant = Tenant.builder()
                .name("Aziz's Studio")
                .status(TenantStatus.ACTIVE)
                .build();
        tenant.setId(tenantId);

        YouTubeAccount ytAccount = YouTubeAccount.builder().build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(ytAccountRepository.findByTenantId(tenantId)).thenReturn(List.of(ytAccount));

        AccountDeletionRequest request = AccountDeletionRequest.builder()
                .confirmation("DELETE")
                .build();

        ResponseEntity<AccountDeletionResponse> response = complianceController.deleteAccount(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isTrue();

        assertThat(user.getStatus()).isEqualTo(UserAccountStatus.DELETED);
        assertThat(user.getEmail()).contains("deleted_");
        assertThat(user.getDisplayName()).isEqualTo("Deleted User");
        assertThat(user.getPhone()).isNull();
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.SUSPENDED);

        verify(oAuthService).disconnectAccount(ytAccount);
        verify(userRepository).save(user);
        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    void deleteAccount_InvalidConfirmation_ThrowsValidationError() {
        AccountDeletionRequest request = AccountDeletionRequest.builder()
                .confirmation("NO")
                .build();

        assertThatThrownBy(() -> complianceController.deleteAccount(request))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> {
                    KidsToonException kte = (KidsToonException) ex;
                    assertThat(kte.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }
}
