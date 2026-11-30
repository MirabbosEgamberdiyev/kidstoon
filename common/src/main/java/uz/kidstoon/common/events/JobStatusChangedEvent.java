package uz.kidstoon.common.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.JobStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobStatusChangedEvent implements Serializable {
    private UUID jobId;
    private JobStatus previousStatus;
    private JobStatus newStatus;
    private String message;
    /** Stable i18n code (see i18n bundles, e.g. job.script.planned); clients/SSE localize it per viewer. */
    private String messageCode;
    private int progressPercent;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
