package uz.kidstoon.api.sse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SseProgressEvent {
    private String eventType; // "STAGE_UPDATE", "STATUS_CHANGE", "PING", "ERROR"
    private UUID jobId;
    private JobStatus jobStatus;
    private StageType currentStage;
    private StageStatus stageStatus;
    private int progressPercentage;
    private String message;
    /** Stable i18n code of the message (e.g. job.script.planned); `message` is localized for the subscriber. */
    private String code;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
