package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.BillingDtos.CreditBalanceResponse;
import uz.kidstoon.api.dto.BillingDtos.CreditLedgerResponse;
import uz.kidstoon.api.dto.BillingDtos.CreditQuoteRequest;
import uz.kidstoon.api.dto.BillingDtos.CreditQuoteResponse;
import uz.kidstoon.api.dto.BillingDtos.PlanResponse;
import uz.kidstoon.api.dto.BillingDtos.RedeemPromoRequest;
import uz.kidstoon.api.dto.BillingDtos.RedeemPromoResponse;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.api.dto.BillingDtos.CheckoutRequest;
import uz.kidstoon.api.dto.BillingDtos.CheckoutResponse;
import uz.kidstoon.api.dto.BillingDtos.InvoiceResponse;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.InvoiceService;
import uz.kidstoon.domain.billing.PricingEngine;
import uz.kidstoon.domain.entity.CreditAccount;
import uz.kidstoon.domain.entity.CreditLedger;
import uz.kidstoon.domain.entity.Invoice;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Plan;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.CreditLedgerRepository;
import uz.kidstoon.domain.repository.InvoiceRepository;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.PlanRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "Billing & Credits", description = "Plan subscriptions, credit account balance, append-only ledger, and quote previews")
@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class BillingController {

    private final PlanRepository planRepository;
    private final CreditService creditService;
    private final CreditLedgerRepository creditLedgerRepository;
    private final PricingEngine pricingEngine;
    private final PaymentOrderRepository paymentOrderRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final PaymentProperties paymentProperties;
    private final TenantRepository tenantRepository;
    private final UserAccountRepository userAccountRepository;

    @Operation(summary = "Get list of all active subscription plans")
    @GetMapping("/plans")
    @org.springframework.cache.annotation.Cacheable(value = uz.kidstoon.api.config.CacheConfig.CACHE_PLANS, key = "'active_plans'")
    public ResponseEntity<List<PlanResponse>> listPlans() {
        List<PlanResponse> plans = planRepository.findByActiveTrueOrderByPriorityAsc().stream()
                .map(this::toPlanResponse)
                .toList();
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                .body(plans);
    }

    @Operation(summary = "Get current tenant's credit account balance and lifetime statistics")
    @GetMapping("/balance")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<CreditBalanceResponse> getBalance(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = resolveTenantId(principal);
        CreditAccount account = creditService.getOrCreateAccount(tenantId);

        return ResponseEntity.ok(CreditBalanceResponse.builder()
                .tenantId(tenantId)
                .balance(account.getBalance())
                .lifetimeGranted(account.getLifetimeGranted())
                .lifetimeSpent(account.getLifetimeSpent())
                .lastGrantAt(account.getLastGrantAt())
                .build());
    }

    @Operation(summary = "Get paginated credit transaction history (append-only ledger)")
    @GetMapping("/ledger")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<Page<CreditLedgerResponse>> getLedger(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = resolveTenantId(principal);
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<CreditLedger> ledgerPage = creditLedgerRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);

        Page<CreditLedgerResponse> responsePage = ledgerPage.map(entry -> CreditLedgerResponse.builder()
                .id(entry.getId())
                .delta(entry.getDelta())
                .balanceAfter(entry.getBalanceAfter())
                .reason(entry.getReason())
                .jobId(entry.getJobId())
                .paymentId(entry.getPaymentId())
                .description(entry.getDescription())
                .createdAt(entry.getCreatedAt())
                .build());

        return ResponseEntity.ok(responsePage);
    }

    @Operation(summary = "Calculate upfront credit cost quote for planned video generation parameters")
    @PostMapping("/quote")
    public ResponseEntity<CreditQuoteResponse> calculateQuote(
            @RequestBody CreditQuoteRequest request
    ) {
        PricingEngine.CreditQuote quote = pricingEngine.calculateQuote(
                request.getDurationSec(),
                request.getFormats(),
                request.getLanguages(),
                request.getQualityMode()
        );

        return ResponseEntity.ok(CreditQuoteResponse.builder()
                .totalCredits(quote.totalCredits())
                .baseCredits(quote.baseCredits())
                .formatMultiplier(quote.formatMultiplier())
                .languageMultiplier(quote.languageMultiplier())
                .qualityMultiplier(quote.qualityMultiplier())
                .durationSec(quote.durationSec())
                .formatCount(quote.formatCount())
                .languageCount(quote.languageCount())
                .qualityMode(quote.qualityMode())
                .build());
    }

    @Operation(summary = "Redeem promo code for free credits")
    @PostMapping("/promo/redeem")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_ADMIN)
    public ResponseEntity<RedeemPromoResponse> redeemPromo(
            @Valid @RequestBody RedeemPromoRequest request,
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        UUID tenantId = resolveTenantId(principal);
        UUID userId = (principal != null && principal.getId() != null) ? principal.getId() : null;
        String ipAddress = servletRequest.getRemoteAddr();

        long creditsGranted = creditService.redeemPromo(
                tenantId,
                userId,
                request.getCode(),
                request.getDeviceFingerprint(),
                ipAddress
        );

        long newBalance = creditService.getBalance(tenantId);

        return ResponseEntity.ok(RedeemPromoResponse.builder()
                .success(true)
                .creditsGranted(creditsGranted)
                .newBalance(newBalance)
                .message("Promo code applied successfully. " + creditsGranted + " credits granted.")
                .build());
    }

    @Operation(summary = "Initiate checkout order and receive redirect URL for Payme, Click, or Stripe")
    @PostMapping("/checkout")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_ADMIN)
    public ResponseEntity<CheckoutResponse> createCheckout(
            @Valid @RequestBody CheckoutRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = resolveTenantId(principal);
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));
        UserAccount user = (principal != null && principal.getId() != null)
                ? userAccountRepository.findById(principal.getId()).orElse(null)
                : null;

        BigDecimal amount;
        long credits;
        String currency = (request.getCurrency() != null && !request.getCurrency().isBlank())
                ? request.getCurrency().toUpperCase()
                : (request.getProvider() == PaymentProviderType.STRIPE ? "USD" : "UZS");
        Plan plan = null;

        if (request.getPlanCode() != null) {
            plan = planRepository.findByCode(request.getPlanCode())
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Plan not found: " + request.getPlanCode()));
            amount = "USD".equalsIgnoreCase(currency) ? plan.getMonthlyPriceUsd() : plan.getMonthlyPriceUzs();
            credits = plan.getMonthlyCredits();
        } else if (request.getCreditsAmount() != null && request.getCreditsAmount() > 0) {
            credits = request.getCreditsAmount();
            amount = "USD".equalsIgnoreCase(currency)
                    ? BigDecimal.valueOf(credits).multiply(new BigDecimal("0.05"))
                    : BigDecimal.valueOf(credits).multiply(new BigDecimal("500"));
        } else {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Either planCode or creditsAmount is required");
        }

        PaymentOrder order = PaymentOrder.builder()
                .tenant(tenant)
                .user(user)
                .provider(request.getProvider())
                .idempotencyKey(UUID.randomUUID().toString())
                .amount(amount)
                .currency(currency)
                .creditsAmount(credits)
                .plan(plan)
                .orderType(plan != null ? "SUBSCRIPTION" : "CREDIT_PACK")
                .status(PaymentOrderStatus.PENDING)
                .state(0)
                .build();

        PaymentOrder saved = paymentOrderRepository.save(order);
        String checkoutUrl = buildCheckoutUrl(saved);

        return ResponseEntity.ok(CheckoutResponse.builder()
                .orderId(saved.getId())
                .provider(saved.getProvider())
                .amount(saved.getAmount())
                .currency(saved.getCurrency())
                .creditsAmount(saved.getCreditsAmount())
                .checkoutUrl(checkoutUrl)
                .build());
    }

    @Operation(summary = "Get paginated list of tax-compliant invoices for current tenant")
    @GetMapping("/invoices")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<Page<InvoiceResponse>> listInvoices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = resolveTenantId(principal);
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Invoice> invoices = invoiceRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);

        Page<InvoiceResponse> responsePage = invoices.map(inv -> InvoiceResponse.builder()
                .id(inv.getId())
                .invoiceNumber(inv.getInvoiceNumber())
                .amount(inv.getAmount())
                .currency(inv.getCurrency())
                .status(inv.getStatus())
                .recipientName(inv.getRecipientName())
                .recipientTaxId(inv.getRecipientTaxId())
                .fiscalReceiptUrl(inv.getFiscalReceiptUrl())
                .paidAt(inv.getPaidAt())
                .build());

        return ResponseEntity.ok(responsePage);
    }

    @Operation(summary = "View printable HTML representation of an invoice")
    @GetMapping(value = "/invoices/{id}/html", produces = "text/html;charset=UTF-8")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<String> getInvoiceHtml(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = resolveTenantId(principal);
        Invoice invoice = invoiceRepository.findById(id)
                .filter(inv -> inv.getTenant().getId().equals(tenantId))
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Invoice not found: " + id));

        String html = invoiceService.renderInvoiceHtml(invoice);
        return ResponseEntity.ok(html);
    }

    private String buildCheckoutUrl(PaymentOrder order) {
        if (order.getProvider() == PaymentProviderType.PAYME) {
            String merchantId = paymentProperties.getPayme().getMerchantId();
            long tiyin = order.getAmount().multiply(BigDecimal.valueOf(100)).longValue();
            String rawParams = "m=" + merchantId + ";ac.order_id=" + order.getId() + ";a=" + tiyin;
            String encoded = Base64.getEncoder().encodeToString(rawParams.getBytes(StandardCharsets.UTF_8));
            return "https://checkout.paycom.uz/" + encoded;
        } else if (order.getProvider() == PaymentProviderType.CLICK) {
            String serviceId = paymentProperties.getClick().getServiceId();
            String merchantId = paymentProperties.getClick().getMerchantId();
            return String.format(
                    "https://my.click.uz/services/pay?service_id=%s&merchant_id=%s&amount=%s&transaction_param=%s",
                    serviceId, merchantId, order.getAmount().toPlainString(), order.getId()
            );
        } else {
            return "https://checkout.stripe.com/pay/cs_test_mock?order_id=" + order.getId();
        }
    }

    private UUID resolveTenantId(UserPrincipal principal) {
        if (principal != null && principal.getTenantId() != null) {
            return principal.getTenantId();
        }
        return TenantContextHolder.getTenantId()
                .orElseThrow(() -> new KidsToonException(ErrorCode.UNAUTHORIZED, "Tenant context required"));
    }

    private PlanResponse toPlanResponse(Plan plan) {
        return PlanResponse.builder()
                .id(plan.getId())
                .code(plan.getCode())
                .nameUz(plan.getNameUz())
                .nameRu(plan.getNameRu())
                .nameEn(plan.getNameEn())
                .monthlyPriceUzs(plan.getMonthlyPriceUzs())
                .monthlyPriceUsd(plan.getMonthlyPriceUsd())
                .monthlyCredits(plan.getMonthlyCredits())
                .maxChannels(plan.getMaxChannels())
                .maxParallelJobs(plan.getMaxParallelJobs())
                .maxVideoSeconds(plan.getMaxVideoSeconds())
                .allowedFormats(plan.getAllowedFormats())
                .priority(plan.getPriority())
                .active(plan.getActive())
                .build();
    }
}
