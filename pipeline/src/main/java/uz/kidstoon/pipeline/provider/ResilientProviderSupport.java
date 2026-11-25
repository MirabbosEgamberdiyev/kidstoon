package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Shared resilience, budget-validation, and cost-tracking helper for all AI provider proxies.
 * Never falls back silently to mock providers on primary failure.
 */
@Slf4j
final class ResilientProviderSupport {

    private ResilientProviderSupport() {
    }

    static <T> T execute(
            String providerTypeKey,
            String configuredType,
            boolean hasMockDelegate,
            Supplier<T> primaryCall,
            String primaryName,
            Supplier<T> mockCall,
            String mockName,
            String operation,
            BigDecimal estimatedCostUsd,
            ProviderCostTracker costTracker,
            CircuitBreaker circuitBreaker,
            Function<T, Integer> promptTokensFn,
            Function<T, Integer> completionTokensFn,
            Function<T, Integer> unitsFn,
            Function<T, BigDecimal> actualCostFn
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        UUID jobId = resolveJobIdFromMdc();

        if ("MOCK".equalsIgnoreCase(configuredType)) {
            if (!hasMockDelegate || mockCall == null) {
                throw new KidsToonException(
                        ErrorCode.VALIDATION_FAILED,
                        "Mock " + providerTypeKey + " provider is disabled outside local/test profiles"
                );
            }
            long start = System.currentTimeMillis();
            T result = mockCall.get();
            costTracker.recordCall(
                    tenantId, jobId, providerTypeKey, mockName, operation + "_MOCK",
                    promptTokensFn.apply(result), completionTokensFn.apply(result), unitsFn.apply(result),
                    System.currentTimeMillis() - start, actualCostFn.apply(result), "MOCK", null
            );
            return result;
        }

        costTracker.validateBudget(tenantId, estimatedCostUsd);
        long start = System.currentTimeMillis();
        try {
            Supplier<T> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, primaryCall);
            T result = decorated.get();
            costTracker.recordCall(
                    tenantId, jobId, providerTypeKey, primaryName, operation,
                    promptTokensFn.apply(result), completionTokensFn.apply(result), unitsFn.apply(result),
                    System.currentTimeMillis() - start, actualCostFn.apply(result), "SUCCESS", null
            );
            return result;
        } catch (Exception e) {
            costTracker.recordCall(
                    tenantId, jobId, providerTypeKey, primaryName, operation,
                    0, 0, 1,
                    System.currentTimeMillis() - start, BigDecimal.ZERO, "FAILED", e.getMessage()
            );
            throw e;
        }
    }

    static boolean isMockMode(String configuredType) {
        return "MOCK".equalsIgnoreCase(configuredType);
    }

    private static UUID resolveJobIdFromMdc() {
        String raw = MDC.get("jobId");
        if (raw == null || raw.isBlank() || "NONE".equalsIgnoreCase(raw)) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
