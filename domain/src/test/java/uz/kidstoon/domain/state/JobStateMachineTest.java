package uz.kidstoon.domain.state;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.domain.entity.VideoJob;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JobStateMachineTest {

    private JobStateMachine stateMachine;
    private VideoJob job;

    @BeforeEach
    void setUp() {
        stateMachine = new JobStateMachine();
        job = VideoJob.builder()
                .topic("Ertaklar olamida")
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .publishMode(PublishMode.PUBLIC_NOW)
                .build();
        job.setId(UUID.randomUUID());
    }

    @Test
    @DisplayName("Should successfully follow full happy-path state machine pipeline to COMPLETED")
    void shouldTransitionThroughFullHappyPath() {
        assertThat(job.getStatus()).isEqualTo(JobStatus.PENDING);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.SCRIPT);

        // 1. PENDING -> SCRIPT_READY
        stateMachine.transition(job, JobStatus.SCRIPT_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.SCRIPT_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.CHARACTERS);

        // 2. SCRIPT_READY -> CHARACTERS_READY
        stateMachine.transition(job, JobStatus.CHARACTERS_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.CHARACTERS_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.MUSIC);

        // 3. CHARACTERS_READY -> MUSIC_READY
        stateMachine.transition(job, JobStatus.MUSIC_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.MUSIC_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.IMAGES);

        // 4. MUSIC_READY -> IMAGES_READY
        stateMachine.transition(job, JobStatus.IMAGES_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.IMAGES_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.CLIPS);

        // 5. IMAGES_READY -> CLIPS_READY
        stateMachine.transition(job, JobStatus.CLIPS_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLIPS_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.RENDER);

        // 6. CLIPS_READY -> RENDERED
        stateMachine.transition(job, JobStatus.RENDERED);
        assertThat(job.getStatus()).isEqualTo(JobStatus.RENDERED);

        // 7. RENDERED -> DISTRIBUTING (Auto-publish mode)
        stateMachine.transition(job, JobStatus.DISTRIBUTING);
        assertThat(job.getStatus()).isEqualTo(JobStatus.DISTRIBUTING);

        // 8. DISTRIBUTING -> COMPLETED
        stateMachine.transition(job, JobStatus.COMPLETED);
        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
    }

    @Test
    @DisplayName("Should require manual approval when publishMode is REQUIRE_APPROVAL")
    void shouldTransitionToAwaitingApprovalWhenConfigured() {
        job.setPublishMode(PublishMode.REQUIRE_APPROVAL);
        job.setStatus(JobStatus.CLIPS_READY);

        stateMachine.transition(job, JobStatus.RENDERED);
        assertThat(stateMachine.getPostRenderStatus(job.getPublishMode()))
                .isEqualTo(JobStatus.AWAITING_APPROVAL);

        stateMachine.transition(job, JobStatus.AWAITING_APPROVAL);
        assertThat(job.getStatus()).isEqualTo(JobStatus.AWAITING_APPROVAL);

        // Transition from Awaiting approval to Distributing
        stateMachine.transition(job, JobStatus.DISTRIBUTING);
        assertThat(job.getStatus()).isEqualTo(JobStatus.DISTRIBUTING);
    }

    @Test
    @DisplayName("Should reject illegal state transition (e.g. PENDING directly to COMPLETED)")
    void shouldThrowOnIllegalStateTransition() {
        assertThatThrownBy(() -> stateMachine.transition(job, JobStatus.COMPLETED))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("PENDING")
                .hasMessageContaining("COMPLETED");
    }

    @Test
    @DisplayName("P1-11: Should allow parallel MUSIC stage to complete before CHARACTERS and converge to IMAGES only when both complete")
    void shouldAllowMusicToCompleteBeforeCharactersFromScriptReady() {
        stateMachine.transition(job, JobStatus.SCRIPT_READY);

        // MUSIC finishes before CHARACTERS
        assertThat(stateMachine.canTransition(job.getStatus(), JobStatus.MUSIC_READY)).isTrue();
        boolean firstReady = stateMachine.completeParallelBranch(job, StageType.MUSIC);
        assertThat(firstReady).isFalse();
        assertThat(job.getStatus()).isEqualTo(JobStatus.MUSIC_READY);
        assertThat(job.isMusicCompleted()).isTrue();
        assertThat(job.isCharactersCompleted()).isFalse();

        // CHARACTERS finishes second -> converges to IMAGES
        boolean secondReady = stateMachine.completeParallelBranch(job, StageType.CHARACTERS);
        assertThat(secondReady).isTrue();
        assertThat(job.getStatus()).isEqualTo(JobStatus.MUSIC_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.IMAGES);
        assertThat(job.isCharactersCompleted()).isTrue();

        stateMachine.transition(job, JobStatus.IMAGES_READY);
        assertThat(job.getStatus()).isEqualTo(JobStatus.IMAGES_READY);
    }

    @Test
    @DisplayName("P1-11: Should allow CHARACTERS before MUSIC and converge to IMAGES only once both finish")
    void shouldJoinCharactersBeforeMusicAndTriggerImagesOnce() {
        stateMachine.transition(job, JobStatus.SCRIPT_READY);

        boolean firstReady = stateMachine.completeParallelBranch(job, StageType.CHARACTERS);
        assertThat(firstReady).isFalse();
        assertThat(job.getStatus()).isEqualTo(JobStatus.CHARACTERS_READY);

        boolean secondReady = stateMachine.completeParallelBranch(job, StageType.MUSIC);
        assertThat(secondReady).isTrue();
        assertThat(job.getStatus()).isEqualTo(JobStatus.MUSIC_READY);
        assertThat(job.getCurrentStage()).isEqualTo(StageType.IMAGES);
    }

    @Test
    @DisplayName("Should reject any transition out of terminal states (COMPLETED and CANCELLED)")
    void shouldNotAllowTransitionFromTerminalStates() {
        job.setStatus(JobStatus.COMPLETED);
        assertThat(stateMachine.canTransition(JobStatus.COMPLETED, JobStatus.PENDING)).isFalse();
        assertThat(stateMachine.canTransition(JobStatus.COMPLETED, JobStatus.DISTRIBUTING)).isFalse();

        job.setStatus(JobStatus.CANCELLED);
        assertThat(stateMachine.canTransition(JobStatus.CANCELLED, JobStatus.PENDING)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = JobStatus.class, names = {"PENDING", "SCRIPT_READY", "RENDERED", "AWAITING_APPROVAL"})
    @DisplayName("Should allow transition to CANCELLED from non-terminal states")
    void shouldAllowCancellationFromNonTerminalStates(JobStatus status) {
        job.setStatus(status);
        stateMachine.transition(job, JobStatus.CANCELLED);
        assertThat(job.getStatus()).isEqualTo(JobStatus.CANCELLED);
        assertThat(job.getCancelledAt()).isNotNull();
    }

    @Test
    @DisplayName("Should resolve correct retry status for failed stages")
    void shouldResolveCorrectRetryTargetStatus() {
        assertThat(stateMachine.getRetryStatus(StageType.SCRIPT)).isEqualTo(JobStatus.PENDING);
        assertThat(stateMachine.getRetryStatus(StageType.CHARACTERS)).isEqualTo(JobStatus.SCRIPT_READY);
        assertThat(stateMachine.getRetryStatus(StageType.MUSIC)).isEqualTo(JobStatus.CHARACTERS_READY);
        assertThat(stateMachine.getRetryStatus(StageType.IMAGES)).isEqualTo(JobStatus.MUSIC_READY);
        assertThat(stateMachine.getRetryStatus(StageType.CLIPS)).isEqualTo(JobStatus.IMAGES_READY);
        assertThat(stateMachine.getRetryStatus(StageType.RENDER)).isEqualTo(JobStatus.CLIPS_READY);
        assertThat(stateMachine.getRetryStatus(StageType.DISTRIBUTION)).isEqualTo(JobStatus.RENDERED);
    }
}
