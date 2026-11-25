package uz.kidstoon.common.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.StageType;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StageFailedEvent implements Serializable {
    private UUID jobId;
    private StageType stage;
    private int attempt;
    private String errorCode;
    private String errorMessage;
    private boolean retryable;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
