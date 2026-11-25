package uz.kidstoon.common.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.StageType;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StageCompletedEvent implements Serializable {
    private UUID jobId;
    private StageType stage;
    private int attempt;
    private String outputRef;
    private BigDecimal costUsd;
    private long durationMs;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
