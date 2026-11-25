package uz.kidstoon.common.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.VideoFormat;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DistributionTriggerEvent implements Serializable {
    private UUID targetId;
    private UUID jobId;
    private UUID tenantId;
    private UUID channelId;
    private VideoFormat format;
    private String language;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
