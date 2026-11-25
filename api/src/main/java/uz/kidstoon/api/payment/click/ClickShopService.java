package uz.kidstoon.api.payment.click;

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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClickShopService {

    public static final int ERROR_SUCCESS = 0;
    public static final int ERROR_SIGN_CHECK_FAILED = -1;
    public static final int ERROR_INCORRECT_AMOUNT = -2;
    public static final int ERROR_ACTION_NOT_FOUND = -3;
    public static final int ERROR_ALREADY_PAID = -4;
    public static final int ERROR_ORDER_NOT_FOUND = -5;
    public static final int ERROR_TRANSACTION_NOT_FOUND = -6;
    public static final int ERROR_REQUEST_ERROR = -8;
    public static final int ERROR_TRANSACTION_CANCELLED = -9;

    public static final int ACTION_PREPARE = 0;
    public static final int ACTION_COMPLETE = 1;

    private final PaymentProperties paymentProperties;
    private final PaymentOrderRepository paymentOrderRepository;
    private final CreditService creditService;

    /**
     * Generates MD5 hash for Click protocol signature verification.
     */
    public String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("MD5 digest algorithm unavailable", e);
        }
    }

    /**
     * Handles Click Prepare request (action = 0).
     */
    @Transactional
    public Map<String, Object> handlePrepare(Map<String, String> params) {
        String clickTransId = params.get("click_trans_id");
        String serviceId = params.get("service_id");
        String merchantTransId = params.get("merchant_trans_id");
        String amountStr = params.get("amount");
        String actionStr = params.get("action");
        String signTime = params.get("sign_time");
        String signString = params.get("sign_string");

        log.info("Processing Click Prepare: transId={}, orderId={}, amount={}", clickTransId, merchantTransId, amountStr);

        // 1. Verify MD5 Signature
        String secretKey = paymentProperties.getClick().getSecretKey();
        if (secretKey == null || secretKey.isBlank() || signString == null || signString.isBlank()) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_SIGN_CHECK_FAILED, "SIGN CHECK FAILED");
        }
        String expectedHash = md5(clickTransId + serviceId + secretKey + merchantTransId + amountStr + actionStr + signTime);

        if (!MessageDigest.isEqual(expectedHash.toLowerCase().getBytes(StandardCharsets.UTF_8), signString.toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            log.warn("Click Prepare signature check failed: transId={}", clickTransId);
            return createResponse(clickTransId, merchantTransId, null, ERROR_SIGN_CHECK_FAILED, "SIGN CHECK FAILED");
        }

        // 2. Validate Order
        UUID orderId;
        try {
            orderId = UUID.fromString(merchantTransId);
        } catch (Exception e) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_ORDER_NOT_FOUND, "Order ID not found");
        }

        PaymentOrder order = paymentOrderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_ORDER_NOT_FOUND, "Order not found");
        }

        if (order.getStatus() == PaymentOrderStatus.PERFORMED) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_ALREADY_PAID, "Already paid");
        }

        if (order.getStatus() == PaymentOrderStatus.CANCELLED) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_TRANSACTION_CANCELLED, "Transaction cancelled");
        }

        // 3. Validate Amount
        BigDecimal requestAmount;
        try {
            requestAmount = new BigDecimal(amountStr);
        } catch (Exception e) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_INCORRECT_AMOUNT, "Invalid amount format");
        }
        if (order.getAmount().compareTo(requestAmount) != 0) {
            log.warn("Click Prepare amount mismatch: order={}, request={}", order.getAmount(), requestAmount);
            return createResponse(clickTransId, merchantTransId, null, ERROR_INCORRECT_AMOUNT, "Incorrect amount");
        }

        // Record external transaction ID
        order.setProvider(PaymentProviderType.CLICK);
        order.setExternalTransactionId(clickTransId);
        order.setState(1);
        paymentOrderRepository.save(order);

        Map<String, Object> response = createResponse(clickTransId, merchantTransId, 1, ERROR_SUCCESS, "Success");
        response.put("merchant_prepare_id", order.getId().hashCode() & 0x7fffffff);
        return response;
    }

    /**
     * Handles Click Complete request (action = 1).
     */
    @Transactional
    public Map<String, Object> handleComplete(Map<String, String> params) {
        String clickTransId = params.get("click_trans_id");
        String serviceId = params.get("service_id");
        String merchantTransId = params.get("merchant_trans_id");
        String merchantPrepareId = params.get("merchant_prepare_id");
        String amountStr = params.get("amount");
        String actionStr = params.get("action");
        String signTime = params.get("sign_time");
        String signString = params.get("sign_string");
        String errorStr = params.get("error");

        log.info("Processing Click Complete: transId={}, orderId={}, prepareId={}, error={}",
                clickTransId, merchantTransId, merchantPrepareId, errorStr);

        // 1. Verify MD5 Signature
        String secretKey = paymentProperties.getClick().getSecretKey();
        if (secretKey == null || secretKey.isBlank() || signString == null || signString.isBlank()) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_SIGN_CHECK_FAILED, "SIGN CHECK FAILED");
        }
        String expectedHash = md5(clickTransId + serviceId + secretKey + merchantTransId + merchantPrepareId + amountStr + actionStr + signTime);

        if (!MessageDigest.isEqual(expectedHash.toLowerCase().getBytes(StandardCharsets.UTF_8), signString.toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            log.warn("Click Complete signature check failed: transId={}", clickTransId);
            return createResponse(clickTransId, merchantTransId, null, ERROR_SIGN_CHECK_FAILED, "SIGN CHECK FAILED");
        }

        // 2. Validate Order
        UUID orderId;
        try {
            orderId = UUID.fromString(merchantTransId);
        } catch (Exception e) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_ORDER_NOT_FOUND, "Order ID not found");
        }

        PaymentOrder order = paymentOrderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_ORDER_NOT_FOUND, "Order not found");
        }

        int incomingError;
        try {
            incomingError = errorStr != null ? Integer.parseInt(errorStr) : 0;
        } catch (NumberFormatException e) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_REQUEST_ERROR, "Invalid error code");
        }

        if (order.getStatus() == PaymentOrderStatus.CANCELLED) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_TRANSACTION_CANCELLED, "Transaction cancelled");
        }

        if (incomingError < 0) {
            if (order.getStatus() == PaymentOrderStatus.PERFORMED) {
                log.warn("Click incoming error < 0 ignored on already performed order {}", order.getId());
                return createResponse(clickTransId, merchantTransId, null, ERROR_ALREADY_PAID, "Already paid");
            }
            log.warn("Click incoming error < 0 for order {}: error={}", order.getId(), incomingError);
            order.setStatus(PaymentOrderStatus.CANCELLED);
            order.setCancelReason(incomingError);
            order.setCancelTime(Instant.now());
            paymentOrderRepository.save(order);
            return createResponse(clickTransId, merchantTransId, null, ERROR_TRANSACTION_CANCELLED, "Cancelled by Click");
        }

        // Validate amount before performing
        BigDecimal requestAmount;
        try {
            requestAmount = new BigDecimal(amountStr);
        } catch (Exception e) {
            return createResponse(clickTransId, merchantTransId, null, ERROR_INCORRECT_AMOUNT, "Invalid amount format");
        }
        if (order.getAmount().compareTo(requestAmount) != 0) {
            log.warn("Click Complete amount mismatch: order={}, request={}", order.getAmount(), requestAmount);
            return createResponse(clickTransId, merchantTransId, null, ERROR_INCORRECT_AMOUNT, "Incorrect amount");
        }

        // Idempotency: if already performed, return success
        if (order.getStatus() == PaymentOrderStatus.PERFORMED) {
            Map<String, Object> response = createResponse(clickTransId, merchantTransId, null, ERROR_SUCCESS, "Success");
            response.put("merchant_confirm_id", order.getId().hashCode() & 0x7fffffff);
            return response;
        }

        // Complete transaction
        order.setStatus(PaymentOrderStatus.PERFORMED);
        order.setState(2);
        order.setPerformTime(Instant.now());
        paymentOrderRepository.save(order);

        // Grant credits to tenant
        creditService.grantCredits(
                order.getTenant().getId(),
                order.getCreditsAmount(),
                CreditLedgerReason.PURCHASE,
                "Click purchase: order " + order.getId(),
                order.getId()
        );

        log.info("Click transaction successfully completed: clickTransId={}, orderId={}, credits={}",
                clickTransId, order.getId(), order.getCreditsAmount());

        Map<String, Object> response = createResponse(clickTransId, merchantTransId, null, ERROR_SUCCESS, "Success");
        response.put("merchant_confirm_id", order.getId().hashCode() & 0x7fffffff);
        return response;
    }

    private Map<String, Object> createResponse(String clickTransId, String merchantTransId, Integer prepareId, int error, String errorNote) {
        Map<String, Object> response = new HashMap<>();
        response.put("click_trans_id", clickTransId != null ? Long.parseLong(clickTransId) : 0L);
        response.put("merchant_trans_id", merchantTransId);
        if (prepareId != null) {
            response.put("merchant_prepare_id", prepareId);
        }
        response.put("error", error);
        response.put("error_note", errorNote);
        return response;
    }
}
