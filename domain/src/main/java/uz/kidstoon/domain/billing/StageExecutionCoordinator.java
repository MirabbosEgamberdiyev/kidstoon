package uz.kidstoon.domain.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.StageRetryDispatcher;

/**
 * Unified stage failure coordinator shared by pipeline and render workers.
 * Records the failed stage attempt, dispatches bounded TTL retries for transient
 * errors, and triggers job failure + credit refund + owner notification upon exhaustion
 * or non-retryable errors.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StageExecutionCoordinator {

    private final JobFailureService jobFailureService;
    private final StageRetryDispatcher retryDispatcher;

    /**
     * Handles an uncaught stage exception after the stage transaction has rolled back.
     *
     * @return {@code true} if the message was re-scheduled for delayed retry (caller should ack original);
     *         {@code false} if permanently failed and refunded (caller should reject to DLQ)
     */
    public boolean handleFailure(StageExecutionEvent event, String inputHash, Exception error) {
        int attempt = Math.max(1, event.getAttempt());
        String errorCode = extractErrorCode(error);

        jobFailureService.recordStageFailure(
                event.getJobId(),
                event.getStage(),
                attempt,
                inputHash,
                errorCode,
                error.getMessage()
        );

        if (retryDispatcher.isRetryable(error) && attempt < retryDispatcher.getMaxAttempts()) {
            retryDispatcher.scheduleStageRetry(event, error);
            return true;
        }

        jobFailureService.failAndRefund(
                event.getJobId(),
                event.getStage(),
                errorCode,
                event.getStage() + " stage failed after " + attempt + " attempt(s): " + error.getMessage()
        );
        return false;
    }

    private String extractErrorCode(Throwable error) {
        Throwable cur = error;
        while (cur != null) {
            if (cur instanceof KidsToonException kex && kex.getErrorCode() != null) {
                return kex.getErrorCode().getCode();
            }
            cur = cur.getCause();
        }
        return "STAGE_FAILED";
    }
}
