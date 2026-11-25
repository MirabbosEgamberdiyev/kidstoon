package uz.kidstoon.domain.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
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
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditService {

    private final CreditAccountRepository creditAccountRepository;
    private final CreditLedgerRepository creditLedgerRepository;
    private final PromoCodeRepository promoCodeRepository;
    private final PromoRedemptionRepository promoRedemptionRepository;
    private final TenantRepository tenantRepository;

    /**
     * Retrieves the current credit balance of a tenant.
     */
    @Transactional(readOnly = true)
    public long getBalance(UUID tenantId) {
        return creditAccountRepository.findByTenantId(tenantId)
                .map(CreditAccount::getBalance)
                .orElse(0L);
    }

    /**
     * Gets or creates the credit account for a tenant.
     */
    @Transactional
    public CreditAccount getOrCreateAccount(UUID tenantId) {
        return creditAccountRepository.findByTenantId(tenantId)
                .orElseGet(() -> {
                    Tenant tenant = tenantRepository.findById(tenantId)
                            .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));
                    CreditAccount account = CreditAccount.builder()
                            .tenantId(tenantId)
                            .tenant(tenant)
                            .balance(0L)
                            .lifetimeGranted(0L)
                            .lifetimeSpent(0L)
                            .build();
                    return creditAccountRepository.save(account);
                });
    }

    /**
     * Atomically reserves credits for a video generation job with pessimistic row locking.
     * Prevents any race conditions, double-spending, or overdrawing under high concurrency.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reserveCredits(UUID tenantId, UUID jobId, long amount) {
        if (amount <= 0) {
            return;
        }

        CreditAccount account = creditAccountRepository.findByTenantIdWithLock(tenantId)
                .orElseGet(() -> getOrCreateAccount(tenantId));

        if (account.getBalance() < amount) {
            log.warn("Insufficient credits for tenant {}: required {}, available {}",
                    tenantId, amount, account.getBalance());
            throw new KidsToonException(
                    ErrorCode.INSUFFICIENT_CREDITS,
                    "Hisobda yetarli kredit mavjud emas. Kerak: " + amount + ", mavjud: " + account.getBalance()
            );
        }

        account.setBalance(account.getBalance() - amount);
        account.setLifetimeSpent(account.getLifetimeSpent() + amount);
        creditAccountRepository.save(account);

        recordLedgerEntry(account.getTenant(), -amount, account.getBalance(), CreditLedgerReason.JOB_RESERVE, jobId, null, "Reserved " + amount + " credits for job " + jobId);

        log.info("Reserved {} credits for job {} on tenant {}. New balance: {}",
                amount, jobId, tenantId, account.getBalance());
    }

    /**
     * Confirms and captures reserved credits upon successful job completion.
     */
    @Transactional
    public void captureCredits(UUID tenantId, UUID jobId, long amount) {
        CreditAccount account = creditAccountRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Credit account not found for tenant: " + tenantId));

        recordLedgerEntry(account.getTenant(), 0L, account.getBalance(), CreditLedgerReason.JOB_CAPTURE, jobId, null, "Captured " + amount + " reserved credits for completed job " + jobId);

        log.info("Captured {} credits for job {} on tenant {}", amount, jobId, tenantId);
    }

    /**
     * Refunds previously reserved credits for a failed or cancelled job.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void refundCredits(UUID tenantId, UUID jobId, long amount, String reason) {
        if (amount <= 0) {
            return;
        }

        CreditAccount account = creditAccountRepository.findByTenantIdWithLock(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Credit account not found for tenant: " + tenantId));

        account.setBalance(account.getBalance() + amount);
        account.setLifetimeSpent(Math.max(0L, account.getLifetimeSpent() - amount));
        creditAccountRepository.save(account);

        recordLedgerEntry(account.getTenant(), amount, account.getBalance(), CreditLedgerReason.JOB_REFUND, jobId, null, "Refunded " + amount + " credits for job " + jobId + (reason != null ? ": " + reason : ""));

        log.info("Refunded {} credits for job {} on tenant {}. New balance: {}",
                amount, jobId, tenantId, account.getBalance());
    }

    /**
     * Grants credits to a tenant (e.g. from plan subscription, manual admin grant, or payment).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void grantCredits(UUID tenantId, long amount, CreditLedgerReason reason, String description, UUID paymentId) {
        if (amount <= 0) {
            return;
        }

        CreditAccount account = creditAccountRepository.findByTenantIdWithLock(tenantId)
                .orElseGet(() -> getOrCreateAccount(tenantId));

        account.setBalance(account.getBalance() + amount);
        account.setLifetimeGranted(account.getLifetimeGranted() + amount);
        account.setLastGrantAt(Instant.now());
        creditAccountRepository.save(account);

        recordLedgerEntry(account.getTenant(), amount, account.getBalance(), reason, null, paymentId, description != null ? description : "Granted " + amount + " credits");

        log.info("Granted {} credits to tenant {} (reason: {}). New balance: {}",
                amount, tenantId, reason, account.getBalance());
    }

    /**
     * Revokes previously purchased/granted credits when an upstream payment is cancelled or refunded.
     * Fails closed with {@link ErrorCode#INSUFFICIENT_CREDITS} if credits have already been spent.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void revokeCredits(UUID tenantId, UUID paymentId, long amount, String reason) {
        if (amount <= 0) {
            return;
        }

        CreditAccount account = creditAccountRepository.findByTenantIdWithLock(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Credit account not found for tenant: " + tenantId));

        if (account.getBalance() < amount) {
            throw new KidsToonException(
                    ErrorCode.INSUFFICIENT_CREDITS,
                    "Cannot revoke " + amount + " credits: remaining balance is only " + account.getBalance()
            );
        }

        account.setBalance(account.getBalance() - amount);
        account.setLifetimeGranted(Math.max(0L, account.getLifetimeGranted() - amount));
        creditAccountRepository.save(account);

        recordLedgerEntry(
                account.getTenant(),
                -amount,
                account.getBalance(),
                CreditLedgerReason.ADMIN_ADJUST,
                null,
                paymentId,
                reason != null ? reason : "Revoked " + amount + " credits for payment " + paymentId
        );

        log.info("Revoked {} credits from tenant {} for payment {}. New balance: {}",
                amount, tenantId, paymentId, account.getBalance());
    }

    private void recordLedgerEntry(Tenant tenant, Long delta, Long balanceAfter, CreditLedgerReason reason, UUID jobId, UUID paymentId, String description) {
        String prevHash = creditLedgerRepository.findFirstByTenantIdOrderByCreatedAtDesc(tenant.getId())
                .map(CreditLedger::getRecordHash)
                .orElse(uz.kidstoon.common.util.AuditHashUtil.GENESIS_HASH);

        String recHash = uz.kidstoon.common.util.AuditHashUtil.sha256(
                prevHash + ":" + tenant.getId() + ":" + delta + ":" + balanceAfter + ":" + reason + ":" + jobId + ":" + paymentId + ":" + Instant.now()
        );

        CreditLedger ledger = CreditLedger.builder()
                .tenant(tenant)
                .delta(delta)
                .balanceAfter(balanceAfter)
                .reason(reason)
                .jobId(jobId)
                .paymentId(paymentId)
                .description(description)
                .previousHash(prevHash)
                .recordHash(recHash)
                .build();
        creditLedgerRepository.save(ledger);
    }

    /**
     * Validates and redeems a promotional code with anti-abuse device/tenant constraints.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long redeemPromo(UUID tenantId, UUID userId, String code, String deviceFingerprint, String ipAddress) {
        if (code == null || code.trim().isEmpty()) {
            throw new KidsToonException(ErrorCode.PROMO_CODE_INVALID, "Promo code cannot be empty");
        }

        String normalizedCode = code.trim().toUpperCase();
        PromoCode promo = promoCodeRepository.findByCodeIgnoreCase(normalizedCode)
                .filter(PromoCode::getActive)
                .orElseThrow(() -> new KidsToonException(ErrorCode.PROMO_CODE_INVALID, "Promo-kod mavjud emas yoki faol emas"));

        if (promo.isExpired()) {
            throw new KidsToonException(ErrorCode.PROMO_CODE_EXPIRED, "Promo-kod muddati o‘tgan");
        }

        if (promo.isExhausted()) {
            throw new KidsToonException(ErrorCode.PROMO_CODE_EXHAUSTED, "Promo-kod limitlari to‘liq ishlatilgan");
        }

        if (promoRedemptionRepository.existsByPromoCodeIdAndTenantId(promo.getId(), tenantId)) {
            throw new KidsToonException(ErrorCode.PROMO_CODE_ALREADY_USED, "Ushbu promo-kod hisobingizda allaqachon ishlatilgan");
        }

        if (deviceFingerprint != null && !deviceFingerprint.isBlank() &&
                promoRedemptionRepository.existsByPromoCodeIdAndDeviceFingerprint(promo.getId(), deviceFingerprint)) {
            throw new KidsToonException(ErrorCode.PROMO_CODE_ALREADY_USED, "Ushbu qurilmadan ushbu promo-kod allaqachon ishlatilgan");
        }

        // Increment usage count
        promo.setCurrentUses(promo.getCurrentUses() + 1);
        promoCodeRepository.save(promo);

        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        PromoRedemption redemption = PromoRedemption.builder()
                .promoCode(promo)
                .tenant(tenant)
                .userId(userId)
                .deviceFingerprint(deviceFingerprint)
                .ipAddress(ipAddress)
                .build();
        promoRedemptionRepository.save(redemption);

        grantCredits(
                tenantId,
                promo.getCreditsReward(),
                CreditLedgerReason.PROMO,
                "Redeemed promo code: " + normalizedCode,
                null
        );

        return promo.getCreditsReward();
    }
}
