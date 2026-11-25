package uz.kidstoon.domain.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.OutboxStatus;
import uz.kidstoon.domain.entity.OutboxMessage;
import uz.kidstoon.domain.repository.OutboxMessageRepository;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxMessageRepository outboxRepository;
    private final ObjectMapper objectMapper;

    /**
     * Enqueues an outbox message within the active transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxMessage publish(String aggregateType, String aggregateId, String eventType, Object payload) {
        try {
            String jsonPayload = objectMapper.writeValueAsString(payload);
            OutboxMessage message = OutboxMessage.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(jsonPayload)
                    .status(OutboxStatus.PENDING)
                    .attempts(0)
                    .build();

            OutboxMessage saved = outboxRepository.save(message);
            log.debug("Outbox message enqueued: id={}, eventType={}, aggregateId={}",
                    saved.getId(), eventType, aggregateId);
            return saved;
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize outbox message payload for eventType={}", eventType, e);
            throw new IllegalArgumentException("Unable to serialize outbox event payload", e);
        }
    }

    /**
     * Helper to enqueue an outbox event with default aggregate type.
     */
    @Transactional
    public OutboxMessage publishEvent(String eventType, String aggregateId, Object payload) {
        return publish("Entity", aggregateId, eventType, payload);
    }

    /**
     * Fetches batch of pending outbox messages for dispatching.
     */
    @Transactional(readOnly = true)
    public List<OutboxMessage> fetchPendingMessages(int batchSize) {
        return outboxRepository.findByStatusOrderByCreatedAtAsc(
                OutboxStatus.PENDING, PageRequest.of(0, batchSize)
        );
    }

    /**
     * Marks outbox message as successfully sent.
     */
    @Transactional
    public void markMessageSent(UUID messageId) {
        outboxRepository.findById(messageId).ifPresent(OutboxMessage::markSent);
    }

    /**
     * Records failure and increments attempts.
     */
    @Transactional
    public void markMessageFailed(UUID messageId, String error) {
        outboxRepository.findById(messageId).ifPresent(m -> m.markFailed(error));
    }
}
