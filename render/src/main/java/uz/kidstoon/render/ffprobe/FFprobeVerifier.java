package uz.kidstoon.render.ffprobe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.render.config.RenderProperties;
import uz.kidstoon.render.ffmpeg.ProcessExecutor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class FFprobeVerifier {

    private final RenderProperties properties;
    private final ProcessExecutor processExecutor;
    private final ObjectMapper objectMapper;

    public void verifyRenderedVideo(Path videoPath, int expectedMinDurationSec) {
        if (!Files.exists(videoPath)) {
            throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "Rendered file does not exist: " + videoPath);
        }

        try {
            long size = Files.size(videoPath);
            if (size < 1000) {
                throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "Rendered file is empty or too small: " + size + " bytes");
            }

            List<String> cmd = List.of(
                    properties.getFfprobePath(),
                    "-v", "error",
                    "-show_entries", "format=duration,size:stream=codec_type,width,height,r_frame_rate",
                    "-of", "json",
                    videoPath.toAbsolutePath().toString()
            );

            String jsonOutput = processExecutor.execute(cmd, Duration.ofSeconds(30));
            JsonNode root = objectMapper.readTree(jsonOutput);

            // 1. Verify format & duration
            double duration = root.path("format").path("duration").asDouble(0.0);
            if (duration <= 0.0) {
                throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "Invalid video duration detected by ffprobe: " + duration);
            }

            if (expectedMinDurationSec > 0 && duration < (expectedMinDurationSec * 0.95)) {
                throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED,
                        String.format("Rendered duration %.1fs is below acceptable 95%% minimum of %ds", duration, expectedMinDurationSec));
            }

            // 2. Verify streams
            JsonNode streams = root.path("streams");
            boolean hasVideo = false;
            boolean hasAudio = false;

            if (streams.isArray()) {
                for (JsonNode stream : streams) {
                    String codecType = stream.path("codec_type").asText();
                    if ("video".equalsIgnoreCase(codecType)) {
                        int w = stream.path("width").asInt(0);
                        int h = stream.path("height").asInt(0);
                        if (w > 0 && h > 0) hasVideo = true;
                    } else if ("audio".equalsIgnoreCase(codecType)) {
                        hasAudio = true;
                    }
                }
            }

            if (!hasVideo) {
                throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "ffprobe verification failed: No valid video stream found");
            }
            if (!hasAudio) {
                throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "ffprobe verification failed: No valid audio stream found");
            }

            log.info("ffprobe verification PASSED for {}: duration={:.1f}s, size={} bytes, video=true, audio=true",
                    videoPath.getFileName(), duration, size);

        } catch (KidsToonException e) {
            throw e;
        } catch (Exception e) {
            log.error("ffprobe verification failed for {}", videoPath, e);
            throw new KidsToonException(ErrorCode.FFPROBE_VERIFICATION_FAILED, "ffprobe error: " + e.getMessage(), e);
        }
    }
}
