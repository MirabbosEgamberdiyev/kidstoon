package uz.kidstoon.scheduler.calendar;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.PublishSlot;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.PublishSlotRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContentCalendarService {

    private final YouTubeChannelRepository channelRepository;
    private final PublishSlotRepository publishSlotRepository;
    private final DistributionTargetRepository targetRepository;
    private final PublishSlotMatcher slotMatcher;

    /**
     * Finds the next non-conflicting publish slot for a given channel and format.
     * Falls back to tomorrow at 18:00 local channel time if no slots are configured.
     */
    @Transactional(readOnly = true)
    public Instant getNextPublishSlot(UUID channelId, VideoFormat format) {
        YouTubeChannel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found: " + channelId));

        return slotMatcher.findNextAvailableSlot(channel, format)
                .orElseGet(() -> {
                    ZoneId zone = ZoneId.of(channel.getTimezone() != null ? channel.getTimezone() : "Asia/Tashkent");
                    return ZonedDateTime.now(zone)
                            .plusDays(1)
                            .withHour(18)
                            .withMinute(0)
                            .withSecond(0)
                            .withNano(0)
                            .toInstant();
                });
    }

    /**
     * Retrieves distribution targets scheduled or published within the specified time range.
     */
    @Transactional(readOnly = true)
    public List<DistributionTarget> getCalendarOverview(Instant start, Instant end) {
        return targetRepository.findForCalendarRange(start, end);
    }

    /**
     * Reschedules a target to a new publish instant.
     */
    @Transactional
    public DistributionTarget rescheduleTarget(UUID targetId, Instant newPublishAt) {
        DistributionTarget target = targetRepository.findById(targetId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Target not found: " + targetId));

        if (newPublishAt.isBefore(Instant.now())) {
            throw new KidsToonException(ErrorCode.YT_INVALID_METADATA, "Cannot reschedule to a past timestamp");
        }

        target.setPublishAt(newPublishAt);
        log.info("Rescheduled target {} to new publish instant: {}", targetId, newPublishAt);
        return targetRepository.save(target);
    }

    /**
     * Configures a new publish slot for a channel.
     */
    @Transactional
    public PublishSlot createSlot(UUID channelId, String cronExpression, String timezone, VideoFormat format) {
        YouTubeChannel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Channel not found: " + channelId));

        PublishSlot slot = PublishSlot.builder()
                .channel(channel)
                .cronExpression(cronExpression)
                .timezone(timezone != null ? timezone : channel.getTimezone())
                .format(format)
                .active(true)
                .build();

        return publishSlotRepository.save(slot);
    }

    @Transactional(readOnly = true)
    public List<PublishSlot> getChannelSlots(UUID channelId) {
        return publishSlotRepository.findByChannelId(channelId);
    }
}
