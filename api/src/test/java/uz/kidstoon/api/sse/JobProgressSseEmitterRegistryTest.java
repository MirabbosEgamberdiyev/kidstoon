package uz.kidstoon.api.sse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JobProgressSseEmitterRegistryTest {

    private JobProgressSseEmitterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new JobProgressSseEmitterRegistry();
    }

    @Test
    @DisplayName("Should register emitter and track active connection count")
    void testRegisterEmitter() {
        UUID jobId = UUID.randomUUID();
        assertThat(registry.getActiveConnectionCount()).isEqualTo(0);

        SseEmitter emitter1 = registry.register(jobId);
        assertThat(emitter1).isNotNull();
        assertThat(registry.getActiveConnectionCount()).isEqualTo(1);

        SseEmitter emitter2 = registry.register(jobId);
        assertThat(emitter2).isNotNull();
        assertThat(registry.getActiveConnectionCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should broadcast progress events without errors")
    void testBroadcast() {
        UUID jobId = UUID.randomUUID();
        registry.register(jobId);

        SseProgressEvent event = SseProgressEvent.builder()
                .eventType("PROGRESS")
                .jobId(jobId)
                .currentStage(uz.kidstoon.common.enums.StageType.RENDER)
                .progressPercentage(75)
                .message("Rendering frames")
                .build();

        // Should not throw
        registry.broadcast(jobId, event);
        assertThat(registry.getActiveConnectionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should send heartbeats to keep idle connections alive")
    void testSendHeartbeat() {
        UUID jobId = UUID.randomUUID();
        registry.register(jobId);

        assertThat(registry.getActiveConnectionCount()).isEqualTo(1);
        registry.sendHeartbeat();
        // Since emitter is valid, connection count remains 1
        assertThat(registry.getActiveConnectionCount()).isEqualTo(1);
    }
}
