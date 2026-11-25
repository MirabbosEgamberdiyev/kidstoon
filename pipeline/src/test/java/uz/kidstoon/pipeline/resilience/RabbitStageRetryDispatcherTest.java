package uz.kidstoon.pipeline.resilience;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.PipelineQueues;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RabbitStageRetryDispatcherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    @DisplayName("P0-9: Should publish retry to TTL retry exchange with exponential backoff expiration and incremented attempt")
    void shouldScheduleExponentialBackoffRetry() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RabbitStageRetryDispatcher dispatcher = new RabbitStageRetryDispatcher(rabbitTemplate, mapper, 3, 30_000L);
        UUID jobId = UUID.randomUUID();
        StageExecutionEvent attempt1 = StageExecutionEvent.builder()
                .jobId(jobId)
                .stage(StageType.SCRIPT)
                .attempt(1)
                .priority(5)
                .build();

        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).send(eq(PipelineQueues.PIPELINE_RETRY_EXCHANGE), eq(PipelineQueues.RK_SCRIPT_RETRY), any(Message.class), any(CorrelationData.class));

        dispatcher.scheduleStageRetry(attempt1, new RuntimeException("Transient 503"));

        ArgumentCaptor<Message> msgCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq(PipelineQueues.PIPELINE_RETRY_EXCHANGE), eq(PipelineQueues.RK_SCRIPT_RETRY), msgCaptor.capture(), any(CorrelationData.class));
        assertThat(msgCaptor.getValue().getMessageProperties().getExpiration()).isEqualTo("30000");
        assertThat(new String(msgCaptor.getValue().getBody())).contains("\"attempt\":2");

        // Attempt 2 -> 60s
        StageExecutionEvent attempt2 = StageExecutionEvent.builder()
                .jobId(jobId)
                .stage(StageType.SCRIPT)
                .attempt(2)
                .priority(5)
                .build();
        dispatcher.scheduleStageRetry(attempt2, new RuntimeException("Transient 503"));

        verify(rabbitTemplate, org.mockito.Mockito.times(2))
                .send(eq(PipelineQueues.PIPELINE_RETRY_EXCHANGE), eq(PipelineQueues.RK_SCRIPT_RETRY), msgCaptor.capture(), any(CorrelationData.class));
        assertThat(msgCaptor.getAllValues().get(2).getMessageProperties().getExpiration()).isEqualTo("60000");
        assertThat(new String(msgCaptor.getAllValues().get(2).getBody())).contains("\"attempt\":3");
    }

    @Test
    @DisplayName("P0-9: Should classify FATAL / REQUIRES_EDIT KidsToonException as non-retryable and 429/transient errors as retryable")
    void shouldClassifyRetryabilityUsingErrorPolicy() {
        RabbitStageRetryDispatcher dispatcher = new RabbitStageRetryDispatcher(rabbitTemplate, new ObjectMapper(), 3, 30_000L);

        assertThat(dispatcher.isRetryable(new KidsToonException(ErrorCode.ACCESS_DENIED))).isFalse();
        assertThat(dispatcher.isRetryable(new IllegalArgumentException("Bad input"))).isFalse();
        assertThat(dispatcher.isRetryable(new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED))).isTrue();
        assertThat(dispatcher.isRetryable(new RuntimeException("Socket timeout"))).isTrue();
    }
}
