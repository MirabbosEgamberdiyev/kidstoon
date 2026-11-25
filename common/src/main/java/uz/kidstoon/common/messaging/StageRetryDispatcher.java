package uz.kidstoon.common.messaging;

import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.StageExecutionEvent;

/**
 * Classifies stage exceptions and dispatches bounded retries to RabbitMQ delayed TTL retry queues.
 */
public interface StageRetryDispatcher {

    int getMaxAttempts();

    boolean isRetryable(Throwable cause);

    void scheduleStageRetry(StageExecutionEvent failedEvent, Throwable cause);

    void scheduleDistributionRetry(DistributionTriggerEvent event, int currentAttempt, Throwable cause);
}
