package uz.kidstoon.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Pageable;
import uz.kidstoon.common.enums.OutboxStatus;
import uz.kidstoon.domain.entity.OutboxMessage;
import uz.kidstoon.domain.repository.OutboxMessageRepository;
import uz.kidstoon.scheduler.jobs.OutboxRelayJob;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxRelayJobTest {

    @Mock
    private OutboxMessageRepository outboxRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private ObjectMapper objectMapper;
    private OutboxRelayJob outboxRelayJob;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        outboxRelayJob = new OutboxRelayJob(outboxRepository, rabbitTemplate, objectMapper);
    }

    @Test
    @DisplayName("P0-7: Should send raw UTF-8 JSON bytes with __TypeId__ header and wait for publisher confirm before marking SENT")
    void shouldSendRawJsonBytesWithTypeIdAndConfirmBeforeMarkingSent() {
        UUID jobId = UUID.randomUUID();
        String json = "{\"jobId\":\"" + jobId + "\",\"stage\":\"CHARACTERS\",\"attempt\":1,\"priority\":8}";
        OutboxMessage msg = OutboxMessage.builder()
                .aggregateType("VideoJob")
                .aggregateId(jobId.toString())
                .eventType("StageExecutionEvent")
                .payload(json)
                .status(OutboxStatus.PENDING)
                .attempts(0)
                .build();
        msg.setId(UUID.randomUUID());

        when(outboxRepository.findByStatusOrderByCreatedAtAsc(eq(OutboxStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of(msg));
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            if (cd != null) {
                cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            }
            return null;
        }).when(rabbitTemplate).send(eq("kidstoon.pipeline"), eq("stage.characters"), any(Message.class), any(CorrelationData.class));

        outboxRelayJob.relayOutboxMessages();

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("kidstoon.pipeline"), eq("stage.characters"), messageCaptor.capture(), any(CorrelationData.class));
        Message sent = messageCaptor.getValue();
        assertThat(new String(sent.getBody(), StandardCharsets.UTF_8)).isEqualTo(json);
        assertThat(sent.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(sent.getMessageProperties().getHeaders().get("__TypeId__"))
                .isEqualTo("uz.kidstoon.common.events.StageExecutionEvent");
        assertThat(msg.getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    @DisplayName("P0-7: Should fail closed and NOT mark SENT when stage is unknown")
    void shouldFailOnUnknownStageInsteadOfSendingToUnroutedKey() {
        UUID jobId = UUID.randomUUID();
        OutboxMessage msg = OutboxMessage.builder()
                .aggregateType("VideoJob")
                .aggregateId(jobId.toString())
                .eventType("StageExecutionEvent")
                .payload("{\"jobId\":\"" + jobId + "\",\"stage\":\"NON_EXISTENT\"}")
                .status(OutboxStatus.PENDING)
                .attempts(0)
                .build();
        msg.setId(UUID.randomUUID());

        when(outboxRepository.findByStatusOrderByCreatedAtAsc(eq(OutboxStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of(msg));

        outboxRelayJob.relayOutboxMessages();

        verify(rabbitTemplate, never()).send(any(), any(), any(Message.class), any());
        verify(rabbitTemplate, never()).convertAndSend(any(), any(), any(Object.class), any(org.springframework.amqp.core.MessagePostProcessor.class));
        assertThat(msg.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(msg.getAttempts()).isEqualTo(1);
    }

    @Test
    @DisplayName("P0-7: Should NOT mark SENT when broker NACKs publisher confirm or returns unroutable message")
    void shouldRetryWhenBrokerNacksConfirm() {
        UUID targetId = UUID.randomUUID();
        OutboxMessage msg = OutboxMessage.builder()
                .aggregateType("DistributionTarget")
                .aggregateId(targetId.toString())
                .eventType("DistributionTriggerEvent")
                .payload("{\"targetId\":\"" + targetId + "\"}")
                .status(OutboxStatus.PENDING)
                .attempts(0)
                .build();
        msg.setId(UUID.randomUUID());

        when(outboxRepository.findByStatusOrderByCreatedAtAsc(eq(OutboxStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of(msg));
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(false, "disk full"));
            return null;
        }).when(rabbitTemplate).send(eq("kidstoon.pipeline"), eq("stage.distribution"), any(Message.class), any(CorrelationData.class));

        outboxRelayJob.relayOutboxMessages();

        assertThat(msg.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(msg.getAttempts()).isEqualTo(1);
        assertThat(msg.getLastError()).contains("NACKed");
    }
}
