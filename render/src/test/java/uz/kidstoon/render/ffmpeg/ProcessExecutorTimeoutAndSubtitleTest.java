package uz.kidstoon.render.ffmpeg;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.render.config.RenderProperties;
import uz.kidstoon.render.ffprobe.FFprobeVerifier;
import uz.kidstoon.render.subtitles.SubtitleGenerator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProcessExecutorTimeoutAndSubtitleTest {

    @Test
    @DisplayName("P1-12: ProcessExecutor enforces timeout even when child process holds stdout open")
    void shouldTimeoutHangingProcessHoldingStdoutOpen() {
        ProcessExecutor executor = new ProcessExecutor();
        boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
        List<String> cmd = isWindows
                ? List.of("powershell", "-NoProfile", "-Command", "Write-Output 'started'; [Console]::Out.Flush(); Start-Sleep -Seconds 30")
                : List.of("sh", "-c", "echo started; sleep 30");

        long startMs = System.currentTimeMillis();
        assertThatThrownBy(() -> executor.execute(cmd, Duration.ofSeconds(1)))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.NETWORK_TIMEOUT));
        long elapsedMs = System.currentTimeMillis() - startMs;

        // Must time out near 1s, definitely never wait 30s for stdout EOF
        assertThat(elapsedMs).isLessThan(10_000L);
    }

    @Test
    @DisplayName("SubtitleGenerator escapes ASS control characters {, }, and backslash inside lyric lines")
    void shouldEscapeAssControlCharactersInLyrics(@TempDir Path tempDir) throws Exception {
        SubtitleGenerator generator = new SubtitleGenerator();
        ObjectMapper mapper = new ObjectMapper();
        var scriptNode = mapper.readTree("""
                {
                  "scenes": [
                    {
                      "startSec": 0.0,
                      "endSec": 4.0,
                      "lyricLines": ["Hello {\\\\fs99}world\\\\\\\\end!"]
                    }
                  ]
                }
                """);

        Path outAss = generator.generateAssSubtitles(scriptNode, VideoFormat.LANDSCAPE_16_9, tempDir.resolve("test.ass"));
        String content = Files.readString(outAss);

        assertThat(content).doesNotContain("{\\fs99}");
        assertThat(content).contains("\\{\\\\fs99\\}world");
    }

    @Test
    @DisplayName("FFprobeVerifier rejects rendered video shorter than 95% of expected duration")
    void shouldRejectVideoShorterThan95Percent(@TempDir Path tempDir) throws Exception {
        Path dummyVideo = tempDir.resolve("out.mp4");
        Files.write(dummyVideo, new byte[2048]);

        ProcessExecutor mockExecutor = mock(ProcessExecutor.class);
        when(mockExecutor.execute(anyList(), any())).thenReturn("""
                {
                  "format": { "duration": "85.0", "size": "2048" },
                  "streams": [
                    { "codec_type": "video", "width": 1920, "height": 1080 },
                    { "codec_type": "audio" }
                  ]
                }
                """);

        FFprobeVerifier verifier = new FFprobeVerifier(new RenderProperties(), mockExecutor, new ObjectMapper());
        assertThatThrownBy(() -> verifier.verifyRenderedVideo(dummyVideo, 100))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.FFPROBE_VERIFICATION_FAILED));
    }

    @Test
    @DisplayName("FFmpegCommandBuilder suppresses verbose stats via -nostats -loglevel error")
    void shouldIncludeNostatsAndErrorLogLevelInCommands(@TempDir Path tempDir) {
        FFmpegCommandBuilder builder = new FFmpegCommandBuilder(new RenderProperties());
        List<String> kbCmd = builder.buildKenBurnsClipCommand(
                tempDir.resolve("img.png"), 5, tempDir.resolve("clip.mp4"));
        assertThat(kbCmd).contains("-nostats", "-loglevel", "error");

        List<String> assembleCmd = builder.buildAssembleCommand(
                List.of(tempDir.resolve("clip.mp4")),
                tempDir.resolve("music.wav"),
                tempDir.resolve("sub.ass"),
                VideoFormat.LANDSCAPE_16_9,
                tempDir.resolve("final.mp4")
        );
        assertThat(assembleCmd).contains("-nostats", "-loglevel", "error");
    }
}
