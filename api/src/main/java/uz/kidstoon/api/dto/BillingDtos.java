package uz.kidstoon.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.PlanCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class BillingDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlanResponse {
        private UUID id;
        private PlanCode code;
        private String nameUz;
        private String nameRu;
        private String nameEn;
        private BigDecimal monthlyPriceUzs;
        private BigDecimal monthlyPriceUsd;
        private Long monthlyCredits;
        private Integer maxChannels;
        private Integer maxParallelJobs;
        private Integer maxVideoSeconds;
        private List<String> allowedFormats;
        private Integer priority;
        private Boolean active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreditBalanceResponse {
        private UUID tenantId;
        private Long balance;
        private Long lifetimeGranted;
        private Long lifetimeSpent;
        private Instant lastGrantAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreditLedgerResponse {
        private UUID id;
        private Long delta;
        private Long balanceAfter;
        private CreditLedgerReason reason;
        private UUID jobId;
        private UUID paymentId;
        private String description;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreditQuoteRequest {
        private Integer durationSec = 60;
        private List<String> formats = List.of("YOUTUBE_16_9");
        private List<String> languages = List.of("uz");
        private String qualityMode = "STANDARD";
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreditQuoteResponse {
        private Long totalCredits;
        private Long baseCredits;
        private Double formatMultiplier;
        private Double languageMultiplier;
        private Double qualityMultiplier;
        private Integer durationSec;
        private Integer formatCount;
        private Integer languageCount;
        private String qualityMode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RedeemPromoRequest {
        @NotBlank(message = "Promo code is required")
        private String code;
        private String deviceFingerprint;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RedeemPromoResponse {
        private boolean success;
        private Long creditsGranted;
        private Long newBalance;
        private String message;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckoutRequest {
        private PlanCode planCode;
        private Long creditsAmount;
        private uz.kidstoon.common.enums.PaymentProviderType provider = uz.kidstoon.common.enums.PaymentProviderType.PAYME;
        private String currency = "UZS";
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckoutResponse {
        private UUID orderId;
        private uz.kidstoon.common.enums.PaymentProviderType provider;
        private BigDecimal amount;
        private String currency;
        private Long creditsAmount;
        private String checkoutUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceResponse {
        private UUID id;
        private String invoiceNumber;
        private BigDecimal amount;
        private String currency;
        private String status;
        private String recipientName;
        private String recipientTaxId;
        private String fiscalReceiptUrl;
        private Instant paidAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffCreditAdjustmentRequest {
        private UUID tenantId;
        private Long delta;
        @NotBlank(message = "Reason is mandatory for audited staff adjustments")
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffRefundRequest {
        @NotBlank(message = "Reason is mandatory for audited staff refunds")
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RevenueReportResponse {
        private BigDecimal totalUzs;
        private BigDecimal totalUsd;
        private Long totalCreditsPurchased;
        private Long successfulOrdersCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentOrderDto {
        private UUID id;
        private UUID tenantId;
        private String tenantName;
        private uz.kidstoon.common.enums.PaymentProviderType provider;
        private String externalTransactionId;
        private BigDecimal amount;
        private String currency;
        private Long creditsAmount;
        private uz.kidstoon.common.enums.PaymentOrderStatus status;
        private Instant performTime;
        private Instant createdAt;
    }
}
