package uz.kidstoon.pipeline.workers;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.billing.StageExecutionCoordinator;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.pipeline.config.RabbitMqTopologyConfig;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScriptStageWorker {

    private final VideoJobRepository jobRepository;
    private final JobStageRunRepository stageRunRepository;
    private final ScriptRepository scriptRepository;
    private final LlmProvider llmProvider;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    @RabbitListener(queues = RabbitMqTopologyConfig.QUEUE_SCRIPT, ackMode = "MANUAL")
    public void processScriptStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing SCRIPT stage for job: {}, attempt: {}", event.getJobId(), event.getAttempt());

        final String[] computedInputHash = {event.getInputHash()};
        try {
            transactionTemplate.executeWithoutResult(status -> {
                VideoJob job = jobRepository.findById(event.getJobId()).orElse(null);
                if (job == null) {
                    log.error("Job not found: {}", event.getJobId());
                    return;
                }

                if (job.getStatus() == JobStatus.CANCELLED) {
                    log.warn("Job {} is cancelled, skipping script generation", job.getId());
                    return;
                }

                String inputHash = HashUtils.computeInputHash(
                        job.getId(), job.getTopic(), job.getDurationSec(), job.getLanguages(),
                        job.getStyle() != null ? job.getStyle().getId() : "default"
                );
                computedInputHash[0] = inputHash;

                // Idempotency check: Reuse existing successful run
                Optional<JobStageRun> existingRun = stageRunRepository
                        .findFirstByJobIdAndStageAndInputHashAndStatus(job.getId(), StageType.SCRIPT, inputHash, StageStatus.SUCCESS);

                if (existingRun.isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful SCRIPT run for job {}", job.getId());
                    advanceToNextStages(job, existingRun.get().getOutputRef());
                    return;
                }

                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.SCRIPT)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                ScriptPromptRequest promptRequest = ScriptPromptRequest.builder()
                        .topic(job.getTopic())
                        .languages(job.getLanguages())
                        .durationSec(job.getDurationSec())
                        .styleName(job.getStyle() != null ? job.getStyle().getName() : "3D Cartoon")
                        .styleSuffix(job.getStyle() != null ? job.getStyle().getImageStyleSuffix() : "")
                        .negativePrompt(job.getStyle() != null ? job.getStyle().getNegativePrompt() : "")
                        .musicStyle(job.getStyle() != null ? job.getStyle().getMusicStyle() : "Joyful nursery rhyme")
                        .build();

                ScriptGenerationResult result = llmProvider.generateScript(promptRequest);

                // Save Script entity
                Script script = Script.builder()
                        .job(job)
                        .language(job.getLanguages().isEmpty() ? "uz" : job.getLanguages().get(0))
                        .jsonPayload(result.getJsonPayload())
                        .schemaVersion(result.getSchemaVersion())
                        .validated(result.isValidated())
                        .build();
                Script savedScript = scriptRepository.save(script);
                if (savedScript != null) {
                    script = savedScript;
                }

                // Update Job State Machine
                stateMachine.transition(job, JobStatus.SCRIPT_READY);
                job.addCost(result.getCostUsd());
                jobRepository.save(job);

                // Complete Stage Run
                run.setStatus(StageStatus.SUCCESS);
                run.setFinishedAt(Instant.now());
                run.setCostUsd(result.getCostUsd());
                run.setOutputRef(script.getId().toString());
                run.setProvider("GEMINI");
                stageRunRepository.save(run);

                advanceToNextStages(job, script.getId().toString());
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed SCRIPT stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute SCRIPT stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void advanceToNextStages(VideoJob job, String scriptRef) {
        java.util.UUID tenantId = job.getTenant() != null ? job.getTenant().getId() : null;
        // Enqueue CHARACTERS stage
        outboxService.publish(
                "VideoJob", job.getId().toString(), "StageExecutionEvent",
                StageExecutionEvent.builder()
                        .jobId(job.getId())
                        .tenantId(tenantId)
                        .stage(StageType.CHARACTERS)
                        .attempt(1)
                        .inputHash(scriptRef)
                        .build()
        );

        // Enqueue MUSIC stage
        outboxService.publish(
                "VideoJob", job.getId().toString(), "StageExecutionEvent",
                StageExecutionEvent.builder()
                        .jobId(job.getId())
                        .tenantId(tenantId)
                        .stage(StageType.MUSIC)
                        .attempt(1)
                        .inputHash(scriptRef)
                        .build()
        );

        // Notify UI via SSE event
        outboxService.publish(
                "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                JobStatusChangedEvent.builder()
                        .jobId(job.getId())
                        .previousStatus(JobStatus.PENDING)
                        .newStatus(JobStatus.SCRIPT_READY)
                        .message("Stsenariy va qahramonlar rejalashtirildi")
                        .messageCode("job.script.planned")
                        .progressPercent(15)
                        .build()
        );
    }
}
