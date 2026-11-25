package uz.kidstoon.pipeline;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.OutboxStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.JobFailureService;
import uz.kidstoon.domain.entity.CreditAccount;
import uz.kidstoon.domain.entity.OutboxMessage;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.OutboxMessageRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.scheduler.jobs.OutboxRelayJob;
import uz.kidstoon.storage.service.StorageService;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RabbitMqPipelineReliabilityIT {

    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @SuppressWarnings("resource")
    static final GenericContainer<?> rabbitmq = new GenericContainer<>(
            DockerImageName.parse("rabbitmq:3.13-management-alpine"))
            .withExposedPorts(5672)
            .withEnv("RABBITMQ_DEFAULT_USER", "kidstoon")
            .withEnv("RABBITMQ_DEFAULT_PASS", "kidstoon_test_pass")
            .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(60)));

    static {
        postgres.start();
        rabbitmq.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);

        registry.add("spring.rabbitmq.host", rabbitmq::getHost);
        registry.add("spring.rabbitmq.port", () -> rabbitmq.getMappedPort(5672));
        registry.add("spring.rabbitmq.username", () -> "kidstoon");
        registry.add("spring.rabbitmq.password", () -> "kidstoon_test_pass");
        registry.add("spring.rabbitmq.dynamic", () -> "true");
        registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false");

        registry.add("kidstoon.pipeline.retry-base-delay-ms", () -> "200");
        registry.add("kidstoon.pipeline.max-attempts", () -> "3");
    }

    @MockBean
    private StorageService storageService;

    @Autowired private AmqpAdmin amqpAdmin;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private OutboxService outboxService;
    @Autowired private OutboxRelayJob outboxRelayJob;
    @Autowired private OutboxMessageRepository outboxMessageRepository;
    @Autowired private StageRetryDispatcher retryDispatcher;
    @Autowired private JobFailureService jobFailureService;
    @Autowired private JobStateMachine jobStateMachine;
    @Autowired private CreditService creditService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private VideoJobRepository videoJobRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("E2E RabbitMQ + PostgreSQL: Outbox raw JSON relay routes all stage events cleanly with broker confirms")
    void shouldDeclareTopologyAndRelayOutboxEventsWithRealBroker() {
        amqpAdmin.initialize();

        QueueInformation charsQueue = amqpAdmin.getQueueInfo(PipelineQueues.QUEUE_CHARACTERS);
        QueueInformation retryQueue = amqpAdmin.getQueueInfo(PipelineQueues.QUEUE_SCRIPT_RETRY);
        assertThat(charsQueue).isNotNull();
        assertThat(retryQueue).isNotNull();

        UUID jobId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        OutboxMessage stageMsg = transactionTemplate.execute(s -> outboxService.publish(
                "VideoJob",
                jobId.toString(),
                "StageExecutionEvent",
                StageExecutionEvent.builder()
                        .jobId(jobId)
                        .tenantId(tenantId)
                        .stage(StageType.CHARACTERS)
                        .attempt(1)
                        .priority(7)
                        .inputHash("abc123")
                        .build()
        ));
        OutboxMessage distMsg = transactionTemplate.execute(s -> outboxService.publishEvent(
                "DistributionTriggerEvent",
                targetId.toString(),
                DistributionTriggerEvent.builder()
                        .targetId(targetId)
                        .jobId(jobId)
                        .tenantId(tenantId)
                        .channelId(UUID.randomUUID())
                        .format(VideoFormat.LANDSCAPE_16_9)
                        .language("uz")
                        .build()
        ));
        OutboxMessage statusMsg = transactionTemplate.execute(s -> outboxService.publish(
                "VideoJob",
                jobId.toString(),
                "JobStatusChangedEvent",
                JobStatusChangedEvent.builder()
                        .jobId(jobId)
                        .previousStatus(JobStatus.PENDING)
                        .newStatus(JobStatus.SCRIPT_READY)
                        .message("Script ready")
                        .progressPercent(15)
                        .build()
        ));

        outboxRelayJob.relayOutboxMessages();

        assertThat(outboxMessageRepository.findById(stageMsg.getId()).orElseThrow().getStatus())
                .isEqualTo(OutboxStatus.SENT);
        assertThat(outboxMessageRepository.findById(distMsg.getId()).orElseThrow().getStatus())
                .isEqualTo(OutboxStatus.SENT);
        assertThat(outboxMessageRepository.findById(statusMsg.getId()).orElseThrow().getStatus())
                .isEqualTo(OutboxStatus.SENT);

        Object receivedStage = rabbitTemplate.receiveAndConvert(PipelineQueues.QUEUE_CHARACTERS, 5000);
        assertThat(receivedStage).isInstanceOf(StageExecutionEvent.class);
        assertThat(((StageExecutionEvent) receivedStage).getJobId()).isEqualTo(jobId);
        assertThat(((StageExecutionEvent) receivedStage).getStage()).isEqualTo(StageType.CHARACTERS);

        Object receivedDist = rabbitTemplate.receiveAndConvert(PipelineQueues.QUEUE_DISTRIBUTION, 5000);
        assertThat(receivedDist).isInstanceOf(DistributionTriggerEvent.class);
        assertThat(((DistributionTriggerEvent) receivedDist).getTargetId()).isEqualTo(targetId);

        Object receivedStatus = rabbitTemplate.receiveAndConvert(PipelineQueues.QUEUE_JOB_STATUS, 5000);
        assertThat(receivedStatus).isInstanceOf(JobStatusChangedEvent.class);
        assertThat(((JobStatusChangedEvent) receivedStatus).getNewStatus()).isEqualTo(JobStatus.SCRIPT_READY);
    }

    @Test
    @DisplayName("E2E RabbitMQ TTL Retry: Failed message waits in retry queue then dead-letters back to primary queue with attempt+1")
    void shouldDeadLetterRetryMessageBackToPrimaryQueueAfterTtlExpires() {
        amqpAdmin.initialize();
        // Drain queue first
        while (rabbitTemplate.receive(PipelineQueues.QUEUE_SCRIPT, 100) != null) {
            // drain
        }

        UUID jobId = UUID.randomUUID();
        retryDispatcher.scheduleStageRetry(
                StageExecutionEvent.builder()
                        .jobId(jobId)
                        .stage(StageType.SCRIPT)
                        .attempt(1)
                        .priority(5)
                        .build(),
                new RuntimeException("Transient 503")
        );

        // Wait up to 5s for 200ms TTL to expire and route back to pipeline.script
        Object redelivered = rabbitTemplate.receiveAndConvert(PipelineQueues.QUEUE_SCRIPT, 5000);
        assertThat(redelivered).isInstanceOf(StageExecutionEvent.class);
        StageExecutionEvent retryEvent = (StageExecutionEvent) redelivered;
        assertThat(retryEvent.getJobId()).isEqualTo(jobId);
        assertThat(retryEvent.getAttempt()).isEqualTo(2);
    }

    @Test
    @DisplayName("E2E PostgreSQL V14: Parallel MUSIC->CHARACTERS join & failAndRefund credit restoration")
    void shouldPersistParallelJoinAndRefundCreditsInRealPostgres() {
        UUID jobId = transactionTemplate.execute(status -> {
            Tenant tenant = tenantRepository.save(Tenant.builder()
                    .name("Pipeline IT Studio")
                    .type(TenantType.PERSONAL)
                    .planId("pro")
                    .status(TenantStatus.ACTIVE)
                    .country("UZ")
                    .build());

            CreditAccount acc = creditService.getOrCreateAccount(tenant.getId());
            creditService.grantCredits(tenant.getId(), 50L,
                    uz.kidstoon.common.enums.CreditLedgerReason.ADMIN_ADJUST, "IT setup", null);

            VideoJob job = videoJobRepository.save(VideoJob.builder()
                    .tenant(tenant)
                    .topic("Parallel join IT")
                    .languages(List.of("uz"))
                    .durationSec(30)
                    .status(JobStatus.SCRIPT_READY)
                    .currentStage(StageType.CHARACTERS)
                    .publishMode(PublishMode.REQUIRE_APPROVAL)
                    .requestedFormats(List.of("16:9"))
                    .creditsReserved(12L)
                    .creditsCharged(0L)
                    .build());
            creditService.reserveCredits(tenant.getId(), job.getId(), 12L);

            assertThat(jobStateMachine.completeParallelBranch(job, StageType.MUSIC)).isFalse();
            assertThat(jobStateMachine.completeParallelBranch(job, StageType.CHARACTERS)).isTrue();
            assertThat(job.isMusicCompleted()).isTrue();
            assertThat(job.isCharactersCompleted()).isTrue();
            assertThat(job.getCurrentStage()).isEqualTo(StageType.IMAGES);
            videoJobRepository.save(job);
            return job.getId();
        });

        VideoJob failedJob = jobFailureService.failAndRefund(jobId, StageType.IMAGES, "SYS_500", "Simulated terminal failure");
        assertThat(failedJob.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(failedJob.getCreditsReserved()).isZero();
        assertThat(creditService.getBalance(failedJob.getTenant().getId())).isEqualTo(50L);
    }
}
