package uz.kidstoon.api.sse;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Component
public class JobProgressSseEmitterRegistry {

    private final Map<UUID, List<SseEmitter>> emitterMap = new ConcurrentHashMap<>();

    private static final long DEFAULT_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes

    /**
     * Registers a new SSE subscription for the specified job.
     */
    public SseEmitter register(UUID jobId) {
        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT_MS);
        emitterMap.computeIfAbsent(jobId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeEmitter(jobId, emitter));
        emitter.onTimeout(() -> removeEmitter(jobId, emitter));
        emitter.onError(e -> removeEmitter(jobId, emitter));

        try {
            // Send initial connection event
            emitter.send(SseEmitter.event()
                    .name("CONNECTED")
                    .data(SseProgressEvent.builder()
                            .eventType("CONNECTED")
                            .jobId(jobId)
                            .message("Connected to job progress event stream")
                            .build(), MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            log.warn("Failed to send initial SSE connection event for job {}", jobId);
            removeEmitter(jobId, emitter);
        }

        return emitter;
    }

    /**
     * Broadcasts a progress event to all active emitters subscribed to the job.
     */
    public void broadcast(UUID jobId, SseProgressEvent event) {
        List<SseEmitter> emitters = emitterMap.get(jobId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        List<SseEmitter> deadEmitters = new CopyOnWriteArrayList<>();

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(event.getEventType())
                        .data(event, MediaType.APPLICATION_JSON));
            } catch (Exception e) {
                deadEmitters.add(emitter);
            }
        }

        if (!deadEmitters.isEmpty()) {
            emitters.removeAll(deadEmitters);
            if (emitters.isEmpty()) {
                emitterMap.remove(jobId);
            }
        }
    }

    private void removeEmitter(UUID jobId, SseEmitter emitter) {
        List<SseEmitter> emitters = emitterMap.get(jobId);
        if (emitters != null) {
            emitters.remove(emitter);
            if (emitters.isEmpty()) {
                emitterMap.remove(jobId);
            }
        }
    }

    /**
     * Periodic 20-second heartbeat to keep 1,000+ idle SSE connections alive across reverse proxies,
     * ALBs, and firewalls, and proactively clean up closed client connections.
     */
    @org.springframework.scheduling.annotation.Scheduled(fixedRate = 20000)
    public void sendHeartbeat() {
        if (emitterMap.isEmpty()) {
            return;
        }

        for (Map.Entry<UUID, List<SseEmitter>> entry : emitterMap.entrySet()) {
            UUID jobId = entry.getKey();
            List<SseEmitter> emitters = entry.getValue();
            List<SseEmitter> dead = new CopyOnWriteArrayList<>();

            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event()
                            .comment("heartbeat")
                            .name("HEARTBEAT")
                            .data(Map.of("type", "HEARTBEAT", "timestamp", System.currentTimeMillis()), MediaType.APPLICATION_JSON));
                } catch (Exception e) {
                    dead.add(emitter);
                }
            }

            if (!dead.isEmpty()) {
                emitters.removeAll(dead);
                if (emitters.isEmpty()) {
                    emitterMap.remove(jobId);
                }
            }
        }
    }

    public int getActiveConnectionCount() {
        return emitterMap.values().stream().mapToInt(List::size).sum();
    }
}
