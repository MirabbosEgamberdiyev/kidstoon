package uz.kidstoon.scheduler.calendar;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.PublishSlot;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.PublishSlotRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class PublishSlotMatcher {

    private final PublishSlotRepository publishSlotRepository;
    private final DistributionTargetRepository targetRepository;

    private static final Duration COLLISION_WINDOW = Duration.ofMinutes(45);

    /**
     * Finds the next available non-conflicting publish instant for a channel and video format.
     */
    public Optional<Instant> findNextAvailableSlot(YouTubeChannel channel, VideoFormat format) {
        List<PublishSlot> slots = publishSlotRepository.findByChannelIdAndActiveTrue(channel.getId());
        if (slots.isEmpty()) {
            log.info("No active publish slots configured for channel: {}", channel.getTitle());
            return Optional.empty();
        }

        // Filter by matching format or universal slots
        List<PublishSlot> matchingSlots = slots.stream()
                .filter(s -> s.getFormat() == null || s.getFormat() == format)
                .toList();

        if (matchingSlots.isEmpty()) {
            matchingSlots = slots;
        }

        List<DistributionTarget> existingTargets = targetRepository.findByChannelIdAndStatus(
                channel.getId(), DistributionStatus.SCHEDULED
        );

        Instant earliestAvailable = null;

        for (PublishSlot slot : matchingSlots) {
            try {
                CronExpression cron = CronExpression.parse(slot.getCronExpression());
                ZoneId zoneId = ZoneId.of(slot.getTimezone() != null ? slot.getTimezone() : "Asia/Tashkent");
                ZonedDateTime current = ZonedDateTime.now(zoneId);

                // Find up to 14 future occurrences to find a collision-free slot
                for (int i = 0; i < 14; i++) {
                    ZonedDateTime next = cron.next(current);
                    if (next == null) {
                        break;
                    }

                    Instant candidateInstant = next.toInstant();

                    boolean hasCollision = existingTargets.stream().anyMatch(t -> {
                        if (t.getPublishAt() == null) return false;
                        Duration diff = Duration.between(t.getPublishAt(), candidateInstant).abs();
                        return diff.compareTo(COLLISION_WINDOW) < 0;
                    });

                    if (!hasCollision) {
                        if (earliestAvailable == null || candidateInstant.isBefore(earliestAvailable)) {
                            earliestAvailable = candidateInstant;
                        }
                        break;
                    }

                    current = next;
                }
            } catch (Exception e) {
                log.warn("Error parsing cron expression '{}' for slot {}: {}",
                        slot.getCronExpression(), slot.getId(), e.getMessage());
            }
        }

        return Optional.ofNullable(earliestAvailable);
    }
}
