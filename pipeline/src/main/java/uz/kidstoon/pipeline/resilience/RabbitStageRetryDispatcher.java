package uz.kidstoon.pipeline.resilience;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.error.ErrorRetryPolicy;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.common.tracing.RabbitMQTraceContextAccessor;
import uz.kidstoon.domain.state.IllegalStateTransitionException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class RabbitStageRetryDispatcher implements StageRetryDispatcher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final int maxAttempts;
    private final long retryBaseDelayMs;

    public RabbitStageRetryDispatcher(
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            @Value("${kidstoon.pipeline.max-attempts:" + PipelineQueues.DEFAULT_MAX_ATTEMPTS + "}") int maxAttempts,
            @Value("${kidstoon.pipeline.retry-base-delay-ms:" + PipelineQueues.DEFAULT_RETRY_BASE_DELAY_MS + "}") long retryBaseDelayMs
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.retryBaseDelayMs = Math.max(10L, retryBaseDelayMs);
    }

    @Override
    public int getMaxAttempts() {
        return maxAttempts;
    }

    @Override
    public boolean isRetryable(Throwable cause) {
        Throwable cur = cause;
        while (cur != null) {
            if (cur instanceof KidsToonException kex) {
                return kex.getErrorCode().getRetryPolicy() == ErrorRetryPolicy.RETRYABLE;
            }
            if (cur instanceof IllegalArgumentException || cur instanceof IllegalStateTransitionException) {
                return false;
            }
            cur = cur.getCause();
        }
        return true;
    }

    @Override
    public void scheduleStageRetry(StageExecutionEvent failedEvent, Throwable cause) {
        int currentAttempt = Math.max(1, failedEvent.getAttempt());
        int nextAttempt = currentAttempt + 1;
        long delayMs = PipelineQueues.computeRetryDelayMs(currentAttempt, retryBaseDelayMs);

        StageExecutionEvent retryEvent = StageExecutionEvent.builder()
                .jobId(failedEvent.getJobId())
                .tenantId(failedEvent.getTenantId())
                .stage(failedEvent.getStage())
                .attempt(nextAttempt)
                .inputHash(failedEvent.getInputHash())
                .priority(failedEvent.getPriority())
                .timestamp(Instant.now())
                .build();

        String routingKey = PipelineQueues.retryRoutingKeyForStage(failedEvent.getStage());
        sendWithExpirationAndConfirm(
                routingKey,
                StageExecutionEvent.class.getName(),
                failedEvent.getPriority(),
                failedEvent.getJobId() != null ? failedEvent.getJobId().toString() : null,
                delayMs,
                retryEvent
        );

        log.warn("Scheduled retry attempt {}/{} for job {} stage {} in {}ms (cause: {})",
                nextAttempt, maxAttempts, failedEvent.getJobId(), failedEvent.getStage(), delayMs,
                cause != null ? cause.getMessage() : "unknown");
    }

    @Override
    public void scheduleDistributionRetry(DistributionTriggerEvent event, int currentAttempt, Throwable cause) {
        long delayMs = PipelineQueues.computeRetryDelayMs(Math.max(1, currentAttempt), retryBaseDelayMs);
        sendWithExpirationAndConfirm(
                PipelineQueues.RK_DISTRIBUTION_RETRY,
                DistributionTriggerEvent.class.getName(),
                5,
                event.getTargetId() != null ? event.getTargetId().toString() : null,
                delayMs,
                event
        );
        log.warn("Scheduled distribution retry for target {} in {}ms (attempt {}, cause: {})",
                event.getTargetId(), delayMs, currentAttempt + 1,
                cause != null ? cause.getMessage() : "unknown");
    }

    private void sendWithExpirationAndConfirm(
            String retryRoutingKey,
            String typeId,
            int priority,
            String aggregateId,
            long delayMs,
            Object payload
    ) {
        try {
            byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding(StandardCharsets.UTF_8.name());
            props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            props.setExpiration(String.valueOf(delayMs));
            props.setHeader("__TypeId__", typeId);
            if (priority > 0) {
                props.setPriority(priority);
            }
            RabbitMQTraceContextAccessor.injectTraceContext(props.getHeaders(), aggregateId);

            Message msg = new Message(jsonBytes, props);
            CorrelationData correlationData = new CorrelationData(UUID.randomUUID().toString());
            rabbitTemplate.send(PipelineQueues.PIPELINE_RETRY_EXCHANGE, retryRoutingKey, msg, correlationData);

            CorrelationData.Confirm confirm = correlationData.getFuture().get(10L, TimeUnit.SECONDS);
            if (confirm == null || !confirm.isAck() || correlationData.getReturned() != null) {
                throw new IllegalStateException("Retry message not confirmed for routingKey=" + retryRoutingKey);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to enqueue delayed retry to " + retryRoutingKey, e);
        }
    }
}
