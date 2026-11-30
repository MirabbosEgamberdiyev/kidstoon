package uz.kidstoon.api.sse;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.messaging.PipelineQueues;

import java.io.IOException;

/**
 * Consumes job status change events from RabbitMQ and pushes them to active SSE subscribers.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobStatusEventListener {

    private final JobProgressSseEmitterRegistry sseRegistry;

    @RabbitListener(queues = PipelineQueues.QUEUE_JOB_STATUS, ackMode = "MANUAL")
    public void onJobStatusChanged(
            JobStatusChangedEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        try {
            if (event != null && event.getJobId() != null) {
                sseRegistry.broadcast(event.getJobId(), SseProgressEvent.builder()
                        .eventType("STATUS_CHANGE")
                        .jobId(event.getJobId())
                        .jobStatus(event.getNewStatus())
                        .progressPercentage(event.getProgressPercent())
                        .code(event.getMessageCode())
                        .message(event.getMessage())
                        .timestamp(event.getTimestamp())
                        .build());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.warn("Failed forwarding SSE status event for job {}: {}",
                    event != null ? event.getJobId() : "null", e.getMessage());
            channel.basicReject(deliveryTag, false);
        }
    }
}
