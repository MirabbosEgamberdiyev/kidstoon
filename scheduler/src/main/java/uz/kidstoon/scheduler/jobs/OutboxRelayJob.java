package uz.kidstoon.scheduler.jobs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.OutboxStatus;
import uz.kidstoon.common.tracing.RabbitMQTraceContextAccessor;
import uz.kidstoon.domain.entity.OutboxMessage;
import uz.kidstoon.domain.repository.OutboxMessageRepository;
import uz.kidstoon.pipeline.config.RabbitMqTopologyConfig;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelayJob {

    private final OutboxMessageRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    private static final int MAX_ATTEMPTS = 5;

    @Scheduled(fixedDelayString = "${kidstoon.scheduler.outbox-relay-ms:5000}")
    @SchedulerLock(name = "OutboxRelayJob", lockAtLeastFor = "PT2S", lockAtMostFor = "PT4M")
    @Transactional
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
                int priority = extractPriority(message.getPayload());

                rabbitTemplate.convertAndSend(
                        RabbitMqTopologyConfig.PIPELINE_EXCHANGE,
                        routingKey,
                        (Object) message.getPayload(),
                        m -> {
                            RabbitMQTraceContextAccessor.injectTraceContext(m.getMessageProperties().getHeaders(), message.getAggregateId());
                            if (priority > 0) {
                                m.getMessageProperties().setPriority(priority);
                            }
                            return m;
                        }
                );

                message.setStatus(OutboxStatus.SENT);
                message.setSentAt(Instant.now());
                log.debug("Successfully relayed outbox message {} ({})", message.getId(), message.getEventType());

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

    private String determineRoutingKey(String eventType, String payloadJson) {
        if ("DistributionTriggerEvent".equalsIgnoreCase(eventType)) {
            return RabbitMqTopologyConfig.RK_DISTRIBUTION;
        }

        if ("StageExecutionEvent".equalsIgnoreCase(eventType)) {
            try {
                JsonNode root = objectMapper.readTree(payloadJson);
                String stage = root.path("stage").asText("").toUpperCase();
                return switch (stage) {
                    case "SCRIPT" -> RabbitMqTopologyConfig.RK_SCRIPT;
                    case "CHARACTER" -> RabbitMqTopologyConfig.RK_CHARACTERS;
                    case "MUSIC" -> RabbitMqTopologyConfig.RK_MUSIC;
                    case "IMAGE" -> RabbitMqTopologyConfig.RK_IMAGES;
                    case "CLIP" -> RabbitMqTopologyConfig.RK_CLIPS;
                    case "RENDER" -> RabbitMqTopologyConfig.RK_RENDER;
                    default -> "stage." + stage.toLowerCase();
                };
            } catch (Exception e) {
                log.warn("Error parsing stage type from payload: {}", e.getMessage());
            }
        }

        return "event." + eventType.toLowerCase();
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
