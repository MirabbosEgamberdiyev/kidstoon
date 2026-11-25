package uz.kidstoon.domain.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.CreditAccount;
import uz.kidstoon.domain.entity.CreditLedger;
import uz.kidstoon.domain.entity.PromoCode;
import uz.kidstoon.domain.entity.PromoRedemption;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.CreditAccountRepository;
import uz.kidstoon.domain.repository.CreditLedgerRepository;
import uz.kidstoon.domain.repository.PromoCodeRepository;
import uz.kidstoon.domain.repository.PromoRedemptionRepository;
import uz.kidstoon.domain.repository.TenantRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditServiceTest {

    @Mock
    private CreditAccountRepository creditAccountRepository;

    @Mock
    private CreditLedgerRepository creditLedgerRepository;

    @Mock
    private PromoCodeRepository promoCodeRepository;

    @Mock
    private PromoRedemptionRepository promoRedemptionRepository;

    @Mock
    private TenantRepository tenantRepository;

    @InjectMocks
    private CreditService creditService;

    private UUID tenantId;
    private Tenant tenant;
    private CreditAccount creditAccount;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        tenant = Tenant.builder().name("Test Studio").build();
        tenant.setId(tenantId);

        creditAccount = CreditAccount.builder()
                .tenantId(tenantId)
                .tenant(tenant)
                .balance(100L)
                .lifetimeGranted(100L)
                .lifetimeSpent(0L)
                .build();
    }

    @Test
    @DisplayName("getBalance returns current balance")
    void testGetBalance() {
        when(creditAccountRepository.findByTenantId(tenantId)).thenReturn(Optional.of(creditAccount));

        long balance = creditService.getBalance(tenantId);
        assertThat(balance).isEqualTo(100L);
    }

    @Test
    @DisplayName("reserveCredits deducts balance and logs JOB_RESERVE ledger entry")
    void testReserveCreditsSuccess() {
        UUID jobId = UUID.randomUUID();
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        creditService.reserveCredits(tenantId, jobId, 30L);

        assertThat(creditAccount.getBalance()).isEqualTo(70L);
        assertThat(creditAccount.getLifetimeSpent()).isEqualTo(30L);

        ArgumentCaptor<CreditLedger> ledgerCaptor = ArgumentCaptor.forClass(CreditLedger.class);
        verify(creditLedgerRepository).save(ledgerCaptor.capture());

        CreditLedger ledger = ledgerCaptor.getValue();
        assertThat(ledger.getDelta()).isEqualTo(-30L);
        assertThat(ledger.getBalanceAfter()).isEqualTo(70L);
        assertThat(ledger.getReason()).isEqualTo(CreditLedgerReason.JOB_RESERVE);
        assertThat(ledger.getJobId()).isEqualTo(jobId);
    }

    @Test
    @DisplayName("reserveCredits throws INSUFFICIENT_CREDITS when balance is lower than required")
    void testReserveCreditsInsufficient() {
        UUID jobId = UUID.randomUUID();
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        assertThatThrownBy(() -> creditService.reserveCredits(tenantId, jobId, 150L))
                .isInstanceOf(KidsToonException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INSUFFICIENT_CREDITS);

        assertThat(creditAccount.getBalance()).isEqualTo(100L);
    }

    @Test
    @DisplayName("captureCredits records JOB_CAPTURE entry in ledger without altering balance")
    void testCaptureCredits() {
        UUID jobId = UUID.randomUUID();
        when(creditAccountRepository.findByTenantId(tenantId)).thenReturn(Optional.of(creditAccount));

        creditService.captureCredits(tenantId, jobId, 30L);

        ArgumentCaptor<CreditLedger> ledgerCaptor = ArgumentCaptor.forClass(CreditLedger.class);
        verify(creditLedgerRepository).save(ledgerCaptor.capture());

        CreditLedger ledger = ledgerCaptor.getValue();
        assertThat(ledger.getDelta()).isEqualTo(0L);
        assertThat(ledger.getBalanceAfter()).isEqualTo(100L);
        assertThat(ledger.getReason()).isEqualTo(CreditLedgerReason.JOB_CAPTURE);
        assertThat(ledger.getJobId()).isEqualTo(jobId);
    }

    @Test
    @DisplayName("refundCredits increments balance and records JOB_REFUND in ledger")
    void testRefundCredits() {
        UUID jobId = UUID.randomUUID();
        creditAccount.setBalance(70L);
        creditAccount.setLifetimeSpent(30L);
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        creditService.refundCredits(tenantId, jobId, 30L, "Job cancelled");

        assertThat(creditAccount.getBalance()).isEqualTo(100L);
        assertThat(creditAccount.getLifetimeSpent()).isEqualTo(0L);

        ArgumentCaptor<CreditLedger> ledgerCaptor = ArgumentCaptor.forClass(CreditLedger.class);
        verify(creditLedgerRepository).save(ledgerCaptor.capture());

        CreditLedger ledger = ledgerCaptor.getValue();
        assertThat(ledger.getDelta()).isEqualTo(30L);
        assertThat(ledger.getBalanceAfter()).isEqualTo(100L);
        assertThat(ledger.getReason()).isEqualTo(CreditLedgerReason.JOB_REFUND);
        assertThat(ledger.getJobId()).isEqualTo(jobId);
    }

    @Test
    @DisplayName("redeemPromo grants reward on valid unused code")
    void testRedeemPromoSuccess() {
        UUID promoId = UUID.randomUUID();
        PromoCode promo = PromoCode.builder()
                .id(promoId)
                .code("WELCOME100")
                .creditsReward(100L)
                .maxUses(10)
                .currentUses(0)
                .active(true)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(promoCodeRepository.findByCodeIgnoreCase("WELCOME100")).thenReturn(Optional.of(promo));
        when(promoRedemptionRepository.existsByPromoCodeIdAndTenantId(promoId, tenantId)).thenReturn(false);
        when(promoRedemptionRepository.existsByPromoCodeIdAndDeviceFingerprint(promoId, "fp-123")).thenReturn(false);
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        long granted = creditService.redeemPromo(tenantId, UUID.randomUUID(), "welcome100", "fp-123", "127.0.0.1");

        assertThat(granted).isEqualTo(100L);
        assertThat(promo.getCurrentUses()).isEqualTo(1);
        assertThat(creditAccount.getBalance()).isEqualTo(200L);
        verify(promoRedemptionRepository).save(any(PromoRedemption.class));
    }

    @Test
    @DisplayName("redeemPromo rejects duplicate redemption by same tenant")
    void testRedeemPromoDuplicateTenant() {
        UUID promoId = UUID.randomUUID();
        PromoCode promo = PromoCode.builder()
                .id(promoId)
                .code("WELCOME100")
                .creditsReward(100L)
                .active(true)
                .build();

        when(promoCodeRepository.findByCodeIgnoreCase("WELCOME100")).thenReturn(Optional.of(promo));
        when(promoRedemptionRepository.existsByPromoCodeIdAndTenantId(promoId, tenantId)).thenReturn(true);

        assertThatThrownBy(() -> creditService.redeemPromo(tenantId, UUID.randomUUID(), "WELCOME100", "fp-123", "127.0.0.1"))
                .isInstanceOf(KidsToonException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.PROMO_CODE_ALREADY_USED);
    }

    @Test
    @DisplayName("P1-8: revokeCredits decrements balance and records negative ADMIN_ADJUST ledger entry")
    void testRevokeCreditsSuccess() {
        UUID paymentId = UUID.randomUUID();
        creditAccount.setBalance(400L);
        creditAccount.setLifetimeGranted(400L);
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        creditService.revokeCredits(tenantId, paymentId, 300L, "Payme payment cancelled");

        assertThat(creditAccount.getBalance()).isEqualTo(100L);
        assertThat(creditAccount.getLifetimeGranted()).isEqualTo(100L);

        ArgumentCaptor<CreditLedger> ledgerCaptor = ArgumentCaptor.forClass(CreditLedger.class);
        verify(creditLedgerRepository).save(ledgerCaptor.capture());

        CreditLedger ledger = ledgerCaptor.getValue();
        assertThat(ledger.getDelta()).isEqualTo(-300L);
        assertThat(ledger.getBalanceAfter()).isEqualTo(100L);
        assertThat(ledger.getReason()).isEqualTo(CreditLedgerReason.ADMIN_ADJUST);
        assertThat(ledger.getPaymentId()).isEqualTo(paymentId);
    }

    @Test
    @DisplayName("P1-8: revokeCredits fails closed with INSUFFICIENT_CREDITS when credits already spent")
    void testRevokeCreditsInsufficientBalance() {
        UUID paymentId = UUID.randomUUID();
        creditAccount.setBalance(50L);
        when(creditAccountRepository.findByTenantIdWithLock(tenantId)).thenReturn(Optional.of(creditAccount));

        assertThatThrownBy(() -> creditService.revokeCredits(tenantId, paymentId, 300L, "Payme payment cancelled"))
                .isInstanceOf(KidsToonException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INSUFFICIENT_CREDITS);

        assertThat(creditAccount.getBalance()).isEqualTo(50L);
    }
}
