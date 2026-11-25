package uz.kidstoon.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import uz.kidstoon.common.enums.*;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;
import uz.kidstoon.youtube.distribution.DistributionPlanner;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class PipelineEndToEndTest {

    private JobStateMachine stateMachine;
    private ScriptSchemaValidator schemaValidator;
    private DistributionPlanner distributionPlanner;

    private DistributionTargetRepository targetRepository;
    private YouTubeChannelRepository channelRepository;
    private ScriptRepository scriptRepository;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        stateMachine = new JobStateMachine();
        objectMapper = new ObjectMapper();
        schemaValidator = new ScriptSchemaValidator(objectMapper);
        schemaValidator.init();

        targetRepository = Mockito.mock(DistributionTargetRepository.class);
        channelRepository = Mockito.mock(YouTubeChannelRepository.class);
        scriptRepository = Mockito.mock(ScriptRepository.class);

        distributionPlanner = new DistributionPlanner(
                targetRepository,
                channelRepository,
                scriptRepository,
                objectMapper
        );
    }

    @Test
    @DisplayName("Should validate script schema and plan multi-channel distribution using real production classes")
    void shouldOrchestrateJobAndPlanDistribution() {
        UUID jobId = UUID.randomUUID();

        VideoJob job = VideoJob.builder()
                .topic("Sehrli bog‘ va quvnoq mevalar")
                .durationSec(60)
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .publishMode(PublishMode.REQUIRE_APPROVAL)
                .languages(List.of("uz", "ru"))
                .requestedFormats(List.of("16:9", "9:16"))
                .budgetLimitUsd(new BigDecimal("10.0000"))
                .costUsd(BigDecimal.ZERO)
                .build();
        job.setId(jobId);

        // 1. Advance through state machine stages
        stateMachine.transition(job, JobStatus.SCRIPT_READY);
        stateMachine.transition(job, JobStatus.CHARACTERS_READY);
        stateMachine.transition(job, JobStatus.MUSIC_READY);
        stateMachine.transition(job, JobStatus.IMAGES_READY);
        stateMachine.transition(job, JobStatus.CLIPS_READY);
        stateMachine.transition(job, JobStatus.RENDERED);
        stateMachine.transition(job, JobStatus.AWAITING_APPROVAL);
        stateMachine.transition(job, JobStatus.DISTRIBUTING);

        assertThat(job.getStatus()).isEqualTo(JobStatus.DISTRIBUTING);

        // 2. Validate real JSON script conforms to script.v1.json
        String validScriptJson = """
                {
                  "title": "Sehrli bog'",
                  "logline": "Sehrli bog'da mevalar do'stlik haqida kuylaydilar",
                  "targetAge": "2-4",
                  "characters": [
                    {
                      "name": "Olmajon",
                      "visualDescriptionEn": "Cute red cartoon apple with big friendly eyes",
                      "personality": "Quvnoq va mehribon"
                    }
                  ],
                  "song": {
                    "languageCode": "uz",
                    "lyrics": "[Intro]\\nSalom!\\n[Verse 1]\\nKeling o'ynaymiz!\\n[Chorus]\\nDo'stlik zo'r!\\n[Outro]\\nXayr do'stlar!",
                    "musicStyleEn": "Upbeat Children Nursery Rhyme",
                    "bpm": 110,
                    "key": "C Major"
                  },
                  "scenes": [
                    {
                      "index": 1,
                      "startSec": 0.0,
                      "endSec": 15.0,
                      "lyricLines": ["Salom!"],
                      "imagePromptEn": "Sunny green orchard with smiling cartoon fruits",
                      "motionPromptEn": "Slow pan right across the orchard",
                      "characters": ["Olmajon"]
                    },
                    {
                      "index": 2,
                      "startSec": 15.0,
                      "endSec": 30.0,
                      "lyricLines": ["Keling o'ynaymiz!"],
                      "imagePromptEn": "Apples dancing happily under the bright sunshine",
                      "motionPromptEn": "Camera tilts up towards the apples jumping",
                      "characters": ["Olmajon"]
                    },
                    {
                      "index": 3,
                      "startSec": 30.0,
                      "endSec": 45.0,
                      "lyricLines": ["Do'stlik zo'r!"],
                      "imagePromptEn": "Pears and apples together sharing sweet treats",
                      "motionPromptEn": "Smooth zoom in on the cheerful dancing fruits",
                      "characters": ["Olmajon"]
                    },
                    {
                      "index": 4,
                      "startSec": 45.0,
                      "endSec": 60.0,
                      "lyricLines": ["Xayr do'stlar!"],
                      "imagePromptEn": "Sunset over orchard with waving friendly cartoon fruits",
                      "motionPromptEn": "Slow pull back showing wide orchard at sunset",
                      "characters": ["Olmajon"]
                    }
                  ],
                  "youtube": {
                    "perLanguage": [
                      {
                        "languageCode": "uz",
                        "title": "Sehrli bog'",
                        "description": "Bolalar uchun yangi multfilm",
                        "tags": ["multfilm", "kidstoon"],
                        "hashtags": ["#kidstoon"]
                      },
                      {
                        "languageCode": "ru",
                        "title": "Волшебный сад",
                        "description": "Мультфильм для детей",
                        "tags": ["мультик"],
                        "hashtags": ["#мультик"]
                      }
                    ]
                  },
                  "safety": {
                    "containsBrandOrCharacterNames": false,
                    "notes": "Original script free of trademarked characters, compliant with COPPA and Made for Kids guidelines"
                  }
                }
                """;

        List<String> errors = schemaValidator.validate(validScriptJson, 60);
        assertThat(errors).isEmpty();

        // 3. Plan distribution with real DistributionPlanner
        Script scriptEntity = Script.builder()
                .job(job)
                .jsonPayload(validScriptJson)
                .build();
        when(scriptRepository.findByJobId(jobId)).thenReturn(List.of(scriptEntity));
        when(targetRepository.save(any(DistributionTarget.class))).thenAnswer(invocation -> invocation.getArgument(0));

        YouTubeChannel channelUz = YouTubeChannel.builder()
                .channelId("UC_UZ_CHANNEL")
                .title("KidsToon O'zbekiston")
                .defaultLanguage("uz")
                .active(true)
                .build();
        channelUz.setId(UUID.randomUUID());

        List<DistributionTarget> targets = distributionPlanner.planDistribution(job, List.of(channelUz));

        assertThat(targets).isNotEmpty();
        // 1 channel x 2 formats (16:9, 9:16) = 2 targets
        assertThat(targets).hasSize(2);
        assertThat(targets.get(0).getTitle()).isEqualTo("Sehrli bog'");
        assertThat(targets.get(0).getStatus()).isEqualTo(DistributionStatus.PLANNED);
    }

    @Test
    @DisplayName("Should reject illegal state transitions in state machine")
    void shouldRejectIllegalStateTransition() {
        VideoJob job = VideoJob.builder()
                .status(JobStatus.PENDING)
                .build();

        // Direct transition from PENDING to DISTRIBUTING is illegal
        assertThatThrownBy(() -> stateMachine.transition(job, JobStatus.DISTRIBUTING))
                .isInstanceOf(RuntimeException.class);
    }
}
