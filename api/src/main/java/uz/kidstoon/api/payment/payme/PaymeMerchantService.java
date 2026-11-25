package uz.kidstoon.api.payment.payme;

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
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.repository.PaymentOrderRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymeMerchantService {

    public static final int ERROR_INSUFFICIENT_PRIVILEGE = -32504;
    public static final int ERROR_INVALID_JSON_RPC_OBJECT = -32600;
    public static final int ERROR_METHOD_NOT_FOUND = -32601;
    public static final int ERROR_ORDER_NOT_FOUND = -31050;
    public static final int ERROR_WRONG_AMOUNT = -31001;
    public static final int ERROR_TRANSACTION_NOT_FOUND = -31003;
    public static final int ERROR_UNABLE_TO_PERFORM_OPERATION = -31008;
    public static final int ERROR_ALREADY_IN_PROGRESS = -31007;

    public static final int STATE_IN_PROGRESS = 1;
    public static final int STATE_DONE = 2;
    public static final int STATE_CANCELED = -1;
    public static final int STATE_CANCELED_AFTER_COMPLETE = -2;

    public static final long TIMEOUT_MS = 12 * 3600 * 1000L; // 12 hours

    private final PaymentProperties paymentProperties;
    private final PaymentOrderRepository paymentOrderRepository;
    private final CreditService creditService;
    private final ObjectMapper objectMapper;

    /**
     * Authenticates HTTP Basic Auth credentials against configured Payme secret key.
     */
    public boolean authenticate(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Basic ")) {
            return false;
        }

        try {
            String base64Credentials = authHeader.substring(6).trim();
            byte[] credDecoded = Base64.getDecoder().decode(base64Credentials);
            String credentials = new String(credDecoded, StandardCharsets.UTF_8);
            String[] values = credentials.split(":", 2);

            if (values.length < 2) {
                return false;
            }

            String login = values[0];
            String password = values[1];
            String expectedSecret = paymentProperties.getPayme().getSecretKey();
            if (expectedSecret == null || expectedSecret.isBlank() || !"Paycom".equals(login)) {
                return false;
            }
            return java.security.MessageDigest.isEqual(
                    expectedSecret.getBytes(StandardCharsets.UTF_8),
                    password.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            log.error("Failed to decode Payme auth header", e);
            return false;
        }
    }

    /**
     * Handles Payme JSON-RPC 2.0 requests.
     */
    @Transactional
    public Map<String, Object> handleRequest(String requestBody, String authHeader) {
        Map<String, Object> response = new HashMap<>();
        response.put("jsonrpc", "2.0");

        if (!authenticate(authHeader)) {
            response.put("error", createError(ERROR_INSUFFICIENT_PRIVILEGE, "Insufficient privilege"));
            response.put("id", null);
            return response;
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(requestBody);
        } catch (Exception e) {
            response.put("error", createError(ERROR_INVALID_JSON_RPC_OBJECT, "Invalid JSON-RPC object"));
            response.put("id", null);
            return response;
        }

        JsonNode idNode = root.get("id");
        Object requestId = (idNode != null && !idNode.isNull()) ? idNode.asText() : null;
        response.put("id", requestId);

        String method = root.has("method") ? root.get("method").asText() : "";
        JsonNode params = root.get("params");

        log.info("Processing Payme JSON-RPC method '{}', id={}", method, requestId);

        try {
            switch (method) {
                case "CheckPerformTransaction" -> response.put("result", checkPerformTransaction(params));
                case "CreateTransaction" -> response.put("result", createTransaction(params));
                case "PerformTransaction" -> response.put("result", performTransaction(params));
                case "CancelTransaction" -> response.put("result", cancelTransaction(params));
                case "CheckTransaction" -> response.put("result", checkTransaction(params));
                case "GetStatement" -> response.put("result", getStatement(params));
                default -> response.put("error", createError(ERROR_METHOD_NOT_FOUND, "Method not found"));
            }
        } catch (PaymeRpcException e) {
            log.warn("Payme RPC business error in method {}: [{}] {}", method, e.getCode(), e.getMessage());
            response.put("error", createError(e.getCode(), e.getMessage()));
        } catch (Exception e) {
            log.error("Payme RPC unhandled error in method {}", method, e);
            response.put("error", createError(ERROR_UNABLE_TO_PERFORM_OPERATION, "Internal operation error: " + e.getMessage()));
        }

        return response;
    }

    private Map<String, Object> checkPerformTransaction(JsonNode params) {
        PaymentOrder order = resolveOrderFromParams(params);
        validateOrderAmount(order, params);

        if (order.getStatus() != PaymentOrderStatus.PENDING) {
            throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Order is not in pending state");
        }

        Map<String, Object> result = new HashMap<>();
        result.put("allow", true);
        return result;
    }

    private Map<String, Object> createTransaction(JsonNode params) {
        String paymeTransId = params.has("id") ? params.get("id").asText() : null;
        long paymeTime = params.has("time") ? params.get("time").asLong() : Instant.now().toEpochMilli();

        PaymentOrder order = resolveOrderFromParams(params);
        validateOrderAmount(order, params);

        // Check if order already has an active transaction with another id
        if (order.getExternalTransactionId() != null && !order.getExternalTransactionId().equals(paymeTransId)) {
            throw new PaymeRpcException(ERROR_ALREADY_IN_PROGRESS, "Order already attached to another transaction");
        }

        if (order.getExternalTransactionId() != null && order.getExternalTransactionId().equals(paymeTransId)) {
            // Already created with this transaction id
            if (order.getState() == STATE_IN_PROGRESS) {
                if (isTimedOut(getCreatedEpochMilli(order))) {
                    order.setState(STATE_CANCELED);
                    order.setStatus(PaymentOrderStatus.CANCELLED);
                    paymentOrderRepository.save(order);
                    throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Transaction timed out");
                }
                return Map.of(
                        "create_time", getCreatedEpochMilli(order),
                        "transaction", order.getId().toString(),
                        "state", order.getState()
                );
            } else {
                throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Transaction in illegal state");
            }
        }

        // Fresh creation
        if (order.getStatus() != PaymentOrderStatus.PENDING) {
            throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Order is not pending");
        }

        order.setProvider(PaymentProviderType.PAYME);
        order.setExternalTransactionId(paymeTransId);
        order.setState(STATE_IN_PROGRESS);
        paymentOrderRepository.save(order);

        log.info("Payme transaction created: paymeId={}, orderId={}", paymeTransId, order.getId());

        return Map.of(
                "create_time", getCreatedEpochMilli(order),
                "transaction", order.getId().toString(),
                "state", STATE_IN_PROGRESS
        );
    }

    private Map<String, Object> performTransaction(JsonNode params) {
        String paymeTransId = params.has("id") ? params.get("id").asText() : null;
        PaymentOrder order = paymentOrderRepository.findByProviderAndExternalTransactionId(PaymentProviderType.PAYME, paymeTransId)
                .orElseThrow(() -> new PaymeRpcException(ERROR_TRANSACTION_NOT_FOUND, "Transaction not found"));

        if (order.getState() == STATE_IN_PROGRESS) {
            if (isTimedOut(getCreatedEpochMilli(order))) {
                order.setState(STATE_CANCELED);
                order.setStatus(PaymentOrderStatus.CANCELLED);
                paymentOrderRepository.save(order);
                throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Transaction timed out");
            }

            order.setState(STATE_DONE);
            order.setStatus(PaymentOrderStatus.PERFORMED);
            order.setPerformTime(Instant.now());
            paymentOrderRepository.save(order);

            // Grant credits to tenant
            creditService.grantCredits(
                    order.getTenant().getId(),
                    order.getCreditsAmount(),
                    CreditLedgerReason.PURCHASE,
                    "Payme purchase: order " + order.getId(),
                    order.getId()
            );

            log.info("Payme transaction successfully performed: paymeId={}, orderId={}, credits={}",
                    paymeTransId, order.getId(), order.getCreditsAmount());

            return Map.of(
                    "transaction", order.getId().toString(),
                    "perform_time", order.getPerformTime().toEpochMilli(),
                    "state", STATE_DONE
            );
        } else if (order.getState() == STATE_DONE) {
            // Idempotent response
            return Map.of(
                    "transaction", order.getId().toString(),
                    "perform_time", order.getPerformTime() != null ? order.getPerformTime().toEpochMilli() : 0,
                    "state", STATE_DONE
            );
        } else {
            throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Transaction already cancelled");
        }
    }

    private Map<String, Object> cancelTransaction(JsonNode params) {
        String paymeTransId = params.has("id") ? params.get("id").asText() : null;
        int reason = params.has("reason") ? params.get("reason").asInt() : 1;

        PaymentOrder order = paymentOrderRepository.findByProviderAndExternalTransactionId(PaymentProviderType.PAYME, paymeTransId)
                .orElseThrow(() -> new PaymeRpcException(ERROR_TRANSACTION_NOT_FOUND, "Transaction not found"));

        if (order.getState() == STATE_IN_PROGRESS) {
            order.setState(STATE_CANCELED);
            order.setStatus(PaymentOrderStatus.CANCELLED);
            order.setCancelReason(reason);
            order.setCancelTime(Instant.now());
            paymentOrderRepository.save(order);
        } else if (order.getState() == STATE_DONE) {
            try {
                creditService.revokeCredits(
                        order.getTenant().getId(),
                        order.getId(),
                        order.getCreditsAmount(),
                        "Payme transaction cancelled (reason=" + reason + ")"
                );
            } catch (KidsToonException ex) {
                log.warn("Cannot cancel Payme order {}: {}", order.getId(), ex.getMessage());
                throw new PaymeRpcException(ERROR_UNABLE_TO_PERFORM_OPERATION, "Cannot cancel transaction: " + ex.getMessage());
            }

            order.setState(STATE_CANCELED_AFTER_COMPLETE);
            order.setStatus(PaymentOrderStatus.CANCELLED);
            order.setCancelReason(reason);
            order.setCancelTime(Instant.now());
            paymentOrderRepository.save(order);

            log.warn("Payme order {} cancelled after performance and {} credits revoked", order.getId(), order.getCreditsAmount());
        } else if (order.getState() == STATE_CANCELED || order.getState() == STATE_CANCELED_AFTER_COMPLETE) {
            // Idempotent cancel response
            log.debug("Payme order {} already cancelled (state={})", order.getId(), order.getState());
        }

        return Map.of(
                "transaction", order.getId().toString(),
                "cancel_time", order.getCancelTime() != null ? order.getCancelTime().toEpochMilli() : Instant.now().toEpochMilli(),
                "state", order.getState()
        );
    }

    private Map<String, Object> checkTransaction(JsonNode params) {
        String paymeTransId = params.has("id") ? params.get("id").asText() : null;
        PaymentOrder order = paymentOrderRepository.findByProviderAndExternalTransactionId(PaymentProviderType.PAYME, paymeTransId)
                .orElseThrow(() -> new PaymeRpcException(ERROR_TRANSACTION_NOT_FOUND, "Transaction not found"));

        Map<String, Object> result = new HashMap<>();
        result.put("create_time", getCreatedEpochMilli(order));
        result.put("perform_time", order.getPerformTime() != null ? order.getPerformTime().toEpochMilli() : 0);
        result.put("cancel_time", order.getCancelTime() != null ? order.getCancelTime().toEpochMilli() : 0);
        result.put("transaction", order.getId().toString());
        result.put("state", order.getState());
        result.put("reason", order.getCancelReason());
        return result;
    }

    private Map<String, Object> getStatement(JsonNode params) {
        long from = params.has("from") ? params.get("from").asLong() : 0;
        long to = params.has("to") ? params.get("to").asLong() : Instant.now().toEpochMilli();

        List<PaymentOrder> orders = paymentOrderRepository
                .findByProviderAndExternalTransactionIdIsNotNullAndCreatedAtBetweenOrderByCreatedAtAsc(
                        PaymentProviderType.PAYME,
                        Instant.ofEpochMilli(from),
                        Instant.ofEpochMilli(to)
                );

        List<Map<String, Object>> transactions = orders.stream().map(o -> {
            Map<String, Object> item = new HashMap<>();
            item.put("id", o.getExternalTransactionId());
            item.put("time", getCreatedEpochMilli(o));
            item.put("amount", toTiyin(o.getAmount()));
            item.put("account", Map.of("order_id", o.getId().toString()));
            item.put("create_time", getCreatedEpochMilli(o));
            item.put("perform_time", o.getPerformTime() != null ? o.getPerformTime().toEpochMilli() : 0);
            item.put("cancel_time", o.getCancelTime() != null ? o.getCancelTime().toEpochMilli() : 0);
            item.put("transaction", o.getId().toString());
            item.put("state", o.getState());
            item.put("reason", o.getCancelReason());
            return item;
        }).toList();

        return Map.of("transactions", transactions);
    }

    private long getCreatedEpochMilli(PaymentOrder order) {
        return (order != null && order.getCreatedAt() != null) ? order.getCreatedAt().toEpochMilli() : Instant.now().toEpochMilli();
    }

    private PaymentOrder resolveOrderFromParams(JsonNode params) {
        if (params == null || !params.has("account")) {
            throw new PaymeRpcException(ERROR_ORDER_NOT_FOUND, "Missing account parameter");
        }

        JsonNode account = params.get("account");
        String orderIdStr = null;
        if (account.has("order_id")) {
            orderIdStr = account.get("order_id").asText();
        } else if (account.has("orderId")) {
            orderIdStr = account.get("orderId").asText();
        }

        if (orderIdStr == null || orderIdStr.isBlank()) {
            throw new PaymeRpcException(ERROR_ORDER_NOT_FOUND, "Order ID missing in account");
        }

        try {
            UUID orderId = UUID.fromString(orderIdStr.trim());
            return paymentOrderRepository.findById(orderId)
                    .orElseThrow(() -> new PaymeRpcException(ERROR_ORDER_NOT_FOUND, "Order not found: " + orderId));
        } catch (IllegalArgumentException e) {
            throw new PaymeRpcException(ERROR_ORDER_NOT_FOUND, "Invalid UUID order format");
        }
    }

    private void validateOrderAmount(PaymentOrder order, JsonNode params) {
        if (!params.has("amount")) {
            throw new PaymeRpcException(ERROR_WRONG_AMOUNT, "Amount missing in request");
        }
        long requestTiyin = params.get("amount").asLong();
        long orderTiyin = toTiyin(order.getAmount());

        if (requestTiyin != orderTiyin) {
            log.warn("Payme wrong amount: expected {} tiyin, received {} tiyin", orderTiyin, requestTiyin);
            throw new PaymeRpcException(ERROR_WRONG_AMOUNT, "Wrong amount");
        }
    }

    private long toTiyin(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).longValue();
    }

    private boolean isTimedOut(long createdAtMs) {
        return (Instant.now().toEpochMilli() - createdAtMs) > TIMEOUT_MS;
    }

    private Map<String, Object> createError(int code, String message) {
        Map<String, Object> error = new HashMap<>();
        error.put("code", code);
        error.put("message", message);
        return error;
    }

    public static class PaymeRpcException extends RuntimeException {
        private final int code;

        public PaymeRpcException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
