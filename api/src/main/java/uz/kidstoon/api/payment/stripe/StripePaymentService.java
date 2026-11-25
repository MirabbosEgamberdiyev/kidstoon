package uz.kidstoon.api.payment.stripe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.repository.PaymentOrderRepository;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripePaymentService {

    public static final long TIMESTAMP_TOLERANCE_SECONDS = 300L;

    private final PaymentProperties paymentProperties;
    private final PaymentOrderRepository paymentOrderRepository;
    private final CreditService creditService;
    private final ObjectMapper objectMapper;

    /**
     * Verifies Stripe webhook HMAC-SHA256 signature against header and enforces 5-minute replay tolerance.
     */
    public boolean verifySignature(String payload, String sigHeader, String secret) {
        if (sigHeader == null || secret == null || secret.isBlank() || payload == null) {
            return false;
        }

        try {
            String timestamp = null;
            String signature = null;

            String[] items = sigHeader.split(",");
            for (String item : items) {
                String[] pair = item.trim().split("=", 2);
                if (pair.length == 2) {
                    if ("t".equals(pair[0])) {
                        timestamp = pair[1];
                    } else if ("v1".equals(pair[0])) {
                        signature = pair[1];
                    }
                }
            }

            if (timestamp == null || signature == null) {
                return false;
            }

            long tsSeconds = Long.parseLong(timestamp);
            long nowSeconds = Instant.now().getEpochSecond();
            if (Math.abs(nowSeconds - tsSeconds) > TIMESTAMP_TOLERANCE_SECONDS) {
                log.warn("Stripe webhook timestamp outside {}s tolerance window (ts={}, now={})",
                        TIMESTAMP_TOLERANCE_SECONDS, tsSeconds, nowSeconds);
                return false;
            }

            String signedPayload = timestamp + "." + payload;
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);
            byte[] hash = sha256Hmac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));

            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            String computedSig = sb.toString();

            return MessageDigest.isEqual(
                    computedSig.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            log.error("Stripe signature verification error", e);
            return false;
        }
    }

    /**
     * Computes HMAC-SHA256 signature string for testing or signing.
     */
    public String computeSignature(String payload, String timestamp, String secret) {
        try {
            String signedPayload = timestamp + "." + payload;
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);
            byte[] hash = sha256Hmac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return "t=" + timestamp + ",v1=" + sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Failed to compute HMAC-SHA256", e);
        }
    }

    /**
     * Handles verified Stripe webhook events.
     */
    @Transactional
    public Map<String, Object> handleWebhook(String payload, String sigHeader) {
        String secret = paymentProperties.getStripe().getWebhookSecret();
        if (!verifySignature(payload, sigHeader, secret)) {
            log.warn("Invalid Stripe webhook signature");
            throw new IllegalArgumentException("Invalid signature");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed JSON payload");
        }

        String eventId = root.has("id") ? root.get("id").asText() : "";
        String eventType = root.has("type") ? root.get("type").asText() : "";
        log.info("Processing Stripe webhook: id={}, type={}", eventId, eventType);

        if ("checkout.session.completed".equals(eventType)) {
            handleCheckoutSessionCompleted(root.path("data").path("object"), eventId);
        } else if ("invoice.payment_failed".equals(eventType)) {
            handleInvoicePaymentFailed(root.path("data").path("object"), eventId);
        }

        return Map.of("received", true);
    }

    private void handleCheckoutSessionCompleted(JsonNode sessionObj, String eventId) {
        String clientRefId = sessionObj.has("client_reference_id") ? sessionObj.get("client_reference_id").asText() : null;
        String sessionId = sessionObj.has("id") ? sessionObj.get("id").asText() : null;

        if (clientRefId == null || clientRefId.isBlank()) {
            // Check metadata
            clientRefId = sessionObj.path("metadata").path("order_id").asText(null);
        }

        if (clientRefId == null) {
            log.warn("Stripe checkout.session.completed without client_reference_id or order_id metadata");
            return;
        }

        UUID orderId;
        try {
            orderId = UUID.fromString(clientRefId);
        } catch (Exception e) {
            log.warn("Invalid UUID in client_reference_id: {}", clientRefId);
            return;
        }

        PaymentOrder order = paymentOrderRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("Stripe payment order not found: {}", orderId);
            return;
        }

        if (order.getStatus() == PaymentOrderStatus.PERFORMED) {
            log.info("Stripe order {} already performed (idempotent skip)", orderId);
            return;
        }

        if (order.getStatus() != PaymentOrderStatus.PENDING) {
            log.warn("Ignoring Stripe checkout.session.completed for non-pending order {} (status={})",
                    orderId, order.getStatus());
            return;
        }

        order.setStatus(PaymentOrderStatus.PERFORMED);
        order.setProvider(PaymentProviderType.STRIPE);
        order.setExternalTransactionId(sessionId != null ? sessionId : eventId);
        order.setPerformTime(Instant.now());
        order.setState(2);
        paymentOrderRepository.save(order);

        // Grant credits to tenant
        creditService.grantCredits(
                order.getTenant().getId(),
                order.getCreditsAmount(),
                CreditLedgerReason.PURCHASE,
                "Stripe Checkout: order " + order.getId(),
                order.getId()
        );

        log.info("Stripe order {} completed, granted {} credits to tenant {}",
                order.getId(), order.getCreditsAmount(), order.getTenant().getId());
    }

    private void handleInvoicePaymentFailed(JsonNode invoiceObj, String eventId) {
        log.warn("Stripe invoice payment failed: eventId={}", eventId);
    }
}
