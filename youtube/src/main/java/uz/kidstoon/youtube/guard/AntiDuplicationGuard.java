package uz.kidstoon.youtube.guard;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.AuditLog;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.repository.AuditLogRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AntiDuplicationGuard {

    private final YouTubeProperties properties;
    private final DistributionTargetRepository targetRepository;
    private final AuditLogRepository auditLogRepository;

    /**
     * Checks if identical video content and metadata is already published to another channel.
     * Throws KidsToonException(DUPLICATE_DISTRIBUTION_DETECTED) if antiDuplicationGuard is active and violated.
     */
    @Transactional(readOnly = true)
    public void validateTarget(DistributionTarget target) {
        if (!properties.isAntiDuplicationGuard()) {
            return;
        }

        List<DistributionTarget> existingJobTargets = targetRepository.findByJobId(target.getJob().getId());

        for (DistributionTarget existing : existingJobTargets) {
            // If already published/uploading to a DIFFERENT channel with the exact same format, language, and title
            if (!existing.getId().equals(target.getId()) &&
                    !existing.getChannel().getId().equals(target.getChannel().getId())) {

                boolean sameFormat = existing.getFormat() == target.getFormat();
                boolean sameLanguage = existing.getLanguage().equalsIgnoreCase(target.getLanguage());
                boolean sameTitle = existing.getTitle().equalsIgnoreCase(target.getTitle());

                if (sameFormat && sameLanguage && sameTitle &&
                        (existing.getStatus() == DistributionStatus.PUBLISHED || existing.getStatus() == DistributionStatus.SCHEDULED)) {

                    String msg = String.format(
                            "Anti-duplication guard: Identical video (Format: %s, Lang: %s, Title: '%s') already published to channel '%s' (ID: %s). Multi-channel duplicate uploads risk YouTube spam penalties.",
                            target.getFormat(), target.getLanguage(), target.getTitle(),
                            existing.getChannel().getTitle(), existing.getChannel().getChannelId()
                    );
                    log.warn(msg);
                    throw new KidsToonException(ErrorCode.DUPLICATE_DISTRIBUTION_DETECTED, msg);
                }
            }
        }
    }

    /**
     * Records an administrator override of the anti-duplication guard into the immutable audit log.
     */
    @Transactional
    public void recordAdminOverride(DistributionTarget target, AppUser adminUser, String reason, String ip) {
        log.info("Admin {} overridden anti-duplication guard for target {}: reason='{}'",
                adminUser.getEmail(), target.getId(), reason);

        AuditLog audit = AuditLog.builder()
                .actor(adminUser)
                .action("ANTI_DUPLICATION_OVERRIDE")
                .entityType("DistributionTarget")
                .entityId(target.getId().toString())
                .beforeJson(String.format("{\"channelId\": \"%s\", \"format\": \"%s\", \"language\": \"%s\"}",
                        target.getChannel().getId(), target.getFormat(), target.getLanguage()))
                .afterJson(String.format("{\"overrideReason\": \"%s\", \"status\": \"%s\"}", reason, target.getStatus()))
                .ip(ip)
                .at(Instant.now())
                .build();

        auditLogRepository.save(audit);
    }
}
