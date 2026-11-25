package uz.kidstoon.domain.state;

import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.domain.entity.VideoJob;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Component
public class JobStateMachine {

    private static final Map<JobStatus, Set<JobStatus>> TRANSITIONS;

    static {
        Map<JobStatus, Set<JobStatus>> map = new EnumMap<>(JobStatus.class);

        map.put(JobStatus.PENDING, EnumSet.of(
                JobStatus.SCRIPT_READY, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.SCRIPT_READY, EnumSet.of(
                JobStatus.CHARACTERS_READY, JobStatus.MUSIC_READY, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.CHARACTERS_READY, EnumSet.of(
                JobStatus.MUSIC_READY, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.MUSIC_READY, EnumSet.of(
                JobStatus.CHARACTERS_READY, JobStatus.IMAGES_READY, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.IMAGES_READY, EnumSet.of(
                JobStatus.CLIPS_READY, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.CLIPS_READY, EnumSet.of(
                JobStatus.RENDERED, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        // When RENDERED: can go to AWAITING_APPROVAL or directly to DISTRIBUTING (if auto publish)
        map.put(JobStatus.RENDERED, EnumSet.of(
                JobStatus.AWAITING_APPROVAL, JobStatus.DISTRIBUTING, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        map.put(JobStatus.AWAITING_APPROVAL, EnumSet.of(
                JobStatus.DISTRIBUTING, JobStatus.CANCELLED, JobStatus.FAILED
        ));

        map.put(JobStatus.DISTRIBUTING, EnumSet.of(
                JobStatus.COMPLETED, JobStatus.PARTIALLY_COMPLETED, JobStatus.FAILED, JobStatus.CANCELLED
        ));

        // Retry transitions from FAILED state back into the active pipeline
        map.put(JobStatus.FAILED, EnumSet.of(
                JobStatus.PENDING,
                JobStatus.SCRIPT_READY,
                JobStatus.CHARACTERS_READY,
                JobStatus.MUSIC_READY,
                JobStatus.IMAGES_READY,
                JobStatus.CLIPS_READY,
                JobStatus.RENDERED,
                JobStatus.DISTRIBUTING,
                JobStatus.CANCELLED
        ));

        map.put(JobStatus.PARTIALLY_COMPLETED, EnumSet.of(
                JobStatus.DISTRIBUTING, JobStatus.COMPLETED, JobStatus.CANCELLED
        ));

        // Terminal states
        map.put(JobStatus.COMPLETED, Collections.emptySet());
        map.put(JobStatus.CANCELLED, Collections.emptySet());

        TRANSITIONS = Collections.unmodifiableMap(map);
    }

    /**
     * Validates whether transition from current status to target status is legal.
     */
    public boolean canTransition(JobStatus current, JobStatus target) {
        if (current == null || target == null) {
            return false;
        }
        Set<JobStatus> allowed = TRANSITIONS.getOrDefault(current, Collections.emptySet());
        return allowed.contains(target);
    }

    /**
     * Executes state transition on the VideoJob entity.
     * Throws IllegalStateTransitionException if transition is invalid.
     */
    public void transition(VideoJob job, JobStatus targetStatus) {
        JobStatus current = job.getStatus();
        if (!canTransition(current, targetStatus)) {
            throw new IllegalStateTransitionException(job.getId(), current, targetStatus);
        }

        job.setStatus(targetStatus);

        // Advance current_stage accordingly
        switch (targetStatus) {
            case PENDING -> job.setCurrentStage(StageType.SCRIPT);
            case SCRIPT_READY -> job.setCurrentStage(StageType.CHARACTERS);
            case CHARACTERS_READY -> job.setCurrentStage(StageType.MUSIC);
            case MUSIC_READY -> job.setCurrentStage(StageType.IMAGES);
            case IMAGES_READY -> job.setCurrentStage(StageType.CLIPS);
            case CLIPS_READY -> job.setCurrentStage(StageType.RENDER);
            case RENDERED -> {
                if (job.getPublishMode() == PublishMode.REQUIRE_APPROVAL) {
                    job.setCurrentStage(StageType.DISTRIBUTION);
                } else {
                    job.setCurrentStage(StageType.DISTRIBUTION);
                }
            }
            case AWAITING_APPROVAL, DISTRIBUTING -> job.setCurrentStage(StageType.DISTRIBUTION);
            case CANCELLED -> job.setCancelledAt(Instant.now());
            case COMPLETED, PARTIALLY_COMPLETED, FAILED -> { /* terminal or semi-terminal */ }
        }
    }

    /**
     * Completes one branch of the parallel (CHARACTERS || MUSIC) fan-out/join step.
     * Caller should hold a pessimistic row lock on {@link VideoJob}.
     *
     * @return {@code true} when BOTH branches are now complete and IMAGES stage should be enqueued
     */
    public boolean completeParallelBranch(VideoJob job, StageType branch) {
        if (branch != StageType.CHARACTERS && branch != StageType.MUSIC) {
            throw new IllegalArgumentException("Parallel join only applies to CHARACTERS and MUSIC, got: " + branch);
        }

        if (branch == StageType.CHARACTERS) {
            job.setCharactersCompleted(true);
            if (job.isMusicCompleted()) {
                if (job.getStatus() != JobStatus.MUSIC_READY && canTransition(job.getStatus(), JobStatus.MUSIC_READY)) {
                    transition(job, JobStatus.MUSIC_READY);
                }
                job.setCurrentStage(StageType.IMAGES);
                return true;
            }
            if (canTransition(job.getStatus(), JobStatus.CHARACTERS_READY)) {
                transition(job, JobStatus.CHARACTERS_READY);
            }
            return false;
        }

        // branch == StageType.MUSIC
        job.setMusicCompleted(true);
        if (job.isCharactersCompleted()) {
            if (canTransition(job.getStatus(), JobStatus.MUSIC_READY)) {
                transition(job, JobStatus.MUSIC_READY);
            }
            job.setCurrentStage(StageType.IMAGES);
            return true;
        }

        if (canTransition(job.getStatus(), JobStatus.MUSIC_READY)) {
            transition(job, JobStatus.MUSIC_READY);
            job.setCurrentStage(StageType.CHARACTERS);
        }
        return false;
    }

    /**
     * Determines the next natural state after RENDERED based on publishMode.
     */
    public JobStatus getPostRenderStatus(PublishMode publishMode) {
        if (publishMode == PublishMode.REQUIRE_APPROVAL) {
            return JobStatus.AWAITING_APPROVAL;
        }
        return JobStatus.DISTRIBUTING;
    }

    /**
     * Determines target status when retrying a failed job.
     */
    public JobStatus getRetryStatus(StageType currentStage) {
        return switch (currentStage) {
            case SCRIPT -> JobStatus.PENDING;
            case CHARACTERS -> JobStatus.SCRIPT_READY;
            case MUSIC -> JobStatus.CHARACTERS_READY;
            case IMAGES -> JobStatus.MUSIC_READY;
            case CLIPS -> JobStatus.IMAGES_READY;
            case RENDER -> JobStatus.CLIPS_READY;
            case DISTRIBUTION -> JobStatus.RENDERED;
        };
    }
}
