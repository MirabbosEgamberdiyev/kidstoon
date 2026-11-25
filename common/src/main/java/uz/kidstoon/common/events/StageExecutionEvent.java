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
public class StageExecutionEvent implements Serializable {
    private UUID jobId;
    private UUID tenantId;
    private StageType stage;
    private int attempt;
    private String inputHash;
    @Builder.Default
    private int priority = 5;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
