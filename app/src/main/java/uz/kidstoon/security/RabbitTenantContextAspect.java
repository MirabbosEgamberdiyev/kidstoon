package uz.kidstoon.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.util.UUID;

/**
 * Establishes and clears {@link TenantContextHolder} around every {@code @RabbitListener} execution.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RabbitTenantContextAspect {

    private final ObjectMapper objectMapper;
    private final VideoJobRepository videoJobRepository;

    @Around("@annotation(org.springframework.amqp.rabbit.annotation.RabbitListener)")
    public Object bindTenantContext(ProceedingJoinPoint pjp) throws Throwable {
        UUID tenantId = extractTenantId(pjp.getArgs());
        boolean boundHere = false;

        if (tenantId != null) {
            TenantContextHolder.setContext(TenantContext.builder().tenantId(tenantId).build());
            boundHere = true;
        }

        try {
            return pjp.proceed();
        } finally {
            if (boundHere) {
                TenantContextHolder.clear();
            }
        }
    }

    private UUID extractTenantId(Object[] args) {
        if (args == null) {
            return null;
        }
        UUID fallbackJobId = null;

        for (Object arg : args) {
            if (arg instanceof StageExecutionEvent event) {
                if (event.getTenantId() != null) {
                    return event.getTenantId();
                }
                fallbackJobId = event.getJobId();
            } else if (arg instanceof DistributionTriggerEvent event) {
                if (event.getTenantId() != null) {
                    return event.getTenantId();
                }
                fallbackJobId = event.getJobId();
            } else if (arg instanceof String json && json.startsWith("{")) {
                try {
                    JsonNode node = objectMapper.readTree(json);
                    if (node.hasNonNull("tenantId")) {
                        return UUID.fromString(node.get("tenantId").asText());
                    }
                    if (node.hasNonNull("jobId")) {
                        fallbackJobId = UUID.fromString(node.get("jobId").asText());
                    }
                } catch (Exception ex) {
                    log.debug("Could not parse Rabbit payload JSON for tenantId: {}", ex.getMessage());
                }
            }
        }

        if (fallbackJobId != null) {
            return videoJobRepository.findById(fallbackJobId)
                    .map(VideoJob::getTenant)
                    .map(t -> t.getId())
                    .orElse(null);
        }
        return null;
    }
}
