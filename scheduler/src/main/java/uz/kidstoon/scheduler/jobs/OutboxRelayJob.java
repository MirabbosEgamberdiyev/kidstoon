package uz.kidstoon.scheduler.jobs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.OutboxStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.tracing.RabbitMQTraceContextAccessor;
import uz.kidstoon.domain.entity.OutboxMessage;
import uz.kidstoon.domain.repository.OutboxMessageRepository;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelayJob {

    private final OutboxMessageRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    private static final int MAX_ATTEMPTS = 5;
    private static final long CONFIRM_TIMEOUT_SECONDS = 10L;

    @Scheduled(fixedDelayString = "${kidstoon.scheduler.outbox-relay-ms:5000}")
    @SchedulerLock(name = "OutboxRelayJob", lockAtLeastFor = "PT2S", lockAtMostFor = "PT4M")
    public void relayOutboxMessages() {
        List<OutboxMessage> pendingMessages = outboxRepository.findByStatusOrderByCreatedAtAsc(
                OutboxStatus.PENDING, PageRequest.of(0, 50)
        );

        if (pendingMessages.isEmpty()) {
            return;
        }

        log.debug("Found {} pending outbox messages to relay", pendingMessages.size());

        for (OutboxMessage message : pendingMessages) {
            try {
                String routingKey = determineRoutingKey(message.getEventType(), message.getPayload());
                String typeId = resolveTypeId(message.getEventType());
                int priority = extractPriority(message.getPayload());

                MessageProperties properties = new MessageProperties();
                properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                properties.setContentEncoding(StandardCharsets.UTF_8.name());
                properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                properties.setHeader("__TypeId__", typeId);
                if (priority > 0) {
                    properties.setPriority(priority);
                }
                RabbitMQTraceContextAccessor.injectTraceContext(properties.getHeaders(), message.getAggregateId());

                byte[] body = message.getPayload().getBytes(StandardCharsets.UTF_8);
                Message amqpMessage = new Message(body, properties);

                String correlationId = message.getId() != null
                        ? message.getId().toString()
                        : UUID.randomUUID().toString();
                CorrelationData correlationData = new CorrelationData(correlationId);

                rabbitTemplate.send(
                        PipelineQueues.PIPELINE_EXCHANGE,
                        routingKey,
                        amqpMessage,
                        correlationData
                );

                CorrelationData.Confirm confirm = correlationData.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (confirm == null || !confirm.isAck()) {
                    String reason = confirm != null ? confirm.getReason() : "null confirm";
                    throw new IllegalStateException("Broker NACKed outbox message " + message.getId() + ": " + reason);
                }
                if (correlationData.getReturned() != null) {
                    throw new IllegalStateException("Message was returned as unroutable for routingKey=" + routingKey);
                }

                message.setStatus(OutboxStatus.SENT);
                message.setSentAt(Instant.now());
                log.debug("Successfully relayed outbox message {} ({}) to {}", message.getId(), message.getEventType(), routingKey);

            } catch (Exception e) {
                log.error("Failed to relay outbox message {}: {}", message.getId(), e.getMessage());
                int attempts = message.getAttempts() + 1;
                message.setAttempts(attempts);
                message.setLastError(e.getMessage());
                if (attempts >= MAX_ATTEMPTS) {
                    message.setStatus(OutboxStatus.FAILED);
                    log.warn("Outbox message {} permanently marked FAILED after {} attempts", message.getId(), attempts);
                }
            }
            outboxRepository.save(message);
        }
    }

    String determineRoutingKey(String eventType, String payloadJson) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalStateException("Outbox eventType must not be blank");
        }

        if ("DistributionTriggerEvent".equalsIgnoreCase(eventType)) {
            return PipelineQueues.RK_DISTRIBUTION;
        }

        if ("JobStatusChangedEvent".equalsIgnoreCase(eventType) || "STATUS_CHANGED".equalsIgnoreCase(eventType)) {
            return PipelineQueues.RK_JOB_STATUS;
        }

        if ("StageExecutionEvent".equalsIgnoreCase(eventType)) {
            String stageText;
            try {
                JsonNode root = objectMapper.readTree(payloadJson);
                stageText = root.path("stage").asText("");
            } catch (Exception e) {
                throw new IllegalStateException("Invalid StageExecutionEvent JSON payload: " + e.getMessage(), e);
            }

            if (stageText.isBlank()) {
                throw new IllegalStateException("StageExecutionEvent missing stage field");
            }

            StageType stageType;
            try {
                stageType = StageType.valueOf(stageText.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("Unknown StageExecutionEvent stage: " + stageText, e);
            }

            if (stageType == StageType.DISTRIBUTION) {
                throw new IllegalStateException("DISTRIBUTION stage must be published via DistributionTriggerEvent");
            }

            return PipelineQueues.routingKeyForStage(stageType);
        }

        throw new IllegalStateException("Unsupported outbox eventType: " + eventType);
    }

    private String resolveTypeId(String eventType) {
        if ("DistributionTriggerEvent".equalsIgnoreCase(eventType)) {
            return DistributionTriggerEvent.class.getName();
        }
        if ("JobStatusChangedEvent".equalsIgnoreCase(eventType) || "STATUS_CHANGED".equalsIgnoreCase(eventType)) {
            return JobStatusChangedEvent.class.getName();
        }
        if ("StageExecutionEvent".equalsIgnoreCase(eventType)) {
            return StageExecutionEvent.class.getName();
        }
        throw new IllegalStateException("Unsupported outbox eventType for __TypeId__: " + eventType);
    }

    private int extractPriority(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return 5;
        }
        try {
            JsonNode root = objectMapper.readTree(payloadJson);
            if (root.has("priority") && !root.get("priority").isNull()) {
                return Math.clamp(root.get("priority").asInt(5), 1, 10);
            }
        } catch (Exception ignored) {
        }
        return 5;
    }
}
