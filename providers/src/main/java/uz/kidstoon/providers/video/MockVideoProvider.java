package uz.kidstoon.providers.video;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;

import java.math.BigDecimal;

@Slf4j
@Service("mockVideoProvider")
@Profile({"local", "test"})
public class MockVideoProvider implements VideoProvider {

    @Override
    public String getProviderName() {
        return "MOCK_VIDEO";
    }

    @Override
    public VideoGenerationResult generateVideoClip(VideoPromptRequest request) {
        int durationSec = request.getDurationSec() > 0 ? request.getDurationSec() : 10;
        int width = request.getWidth() > 0 ? request.getWidth() : 1920;
        int height = request.getHeight() > 0 ? request.getHeight() : 1080;

        log.info("MockVideoProvider flagging video clip for FFmpeg Ken Burns pan/zoom generation (duration: {}s)", durationSec);

        // Mark as fallback Ken Burns motion clip so render worker generates high-quality smooth motion from scene image
        return VideoGenerationResult.builder()
                .videoBytes(new byte[0]) // Will be synthesized via FFmpeg filter in render stage
                .mimeType("video/mp4")
                .width(width)
                .height(height)
                .durationMs(durationSec * 1000L)
                .costUsd(BigDecimal.ZERO)
                .providerTaskId("mock-video-kenburns-" + System.currentTimeMillis())
                .isFallbackKenBurns(true)
                .build();
    }
}
