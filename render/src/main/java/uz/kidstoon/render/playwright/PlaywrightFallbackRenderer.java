package uz.kidstoon.render.playwright;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.render.config.RenderProperties;
import uz.kidstoon.render.ffmpeg.ProcessExecutor;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class PlaywrightFallbackRenderer {

    private final RenderProperties properties;
    private final ProcessExecutor processExecutor;

    public Path renderSceneToVideo(int durationSec, Path outputPath) {
        log.info("Rendering 2D animation scene via Playwright fallback for {}s", durationSec);

        Path framesDir = null;
        try {
            framesDir = Files.createTempDirectory("kidstoon_playwright_frames_");

            // Read HTML template
            ClassPathResource templateResource = new ClassPathResource("templates/scene_2d_template.html");
            String htmlContent;
            try (InputStream in = templateResource.getInputStream()) {
                htmlContent = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }

            int fps = 30;
            int totalFrames = durationSec * fps;

            try (Playwright playwright = Playwright.create()) {
                Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
                Page page = browser.newPage(new Browser.NewPageOptions().setViewportSize(1920, 1080));

                page.setContent(htmlContent);

                // Capture each frame
                for (int frame = 0; frame < totalFrames; frame++) {
                    double t = (double) frame / fps;
                    page.evaluate("render(" + t + ")");

                    Path framePath = framesDir.resolve(String.format("frame_%05d.png", frame));
                    page.screenshot(new Page.ScreenshotOptions().setPath(framePath));
                }

                browser.close();
            }

            // Encode frames to MP4 using FFmpeg
            List<String> encodeCmd = List.of(
                    properties.getFfmpegPath(),
                    "-y",
                    "-r", String.valueOf(fps),
                    "-i", framesDir.resolve("frame_%05d.png").toAbsolutePath().toString(),
                    "-c:v", "libx264",
                    "-crf", "18",
                    "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart",
                    outputPath.toAbsolutePath().toString()
            );

            processExecutor.execute(encodeCmd, Duration.ofMinutes(5));
            log.info("Playwright 2D animation scene successfully encoded to {}", outputPath);
            return outputPath;

        } catch (Exception e) {
            log.error("Failed to render Playwright 2D fallback animation", e);
            throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED, "Playwright render failed: " + e.getMessage(), e);
        } finally {
            if (framesDir != null) {
                try {
                    org.springframework.util.FileSystemUtils.deleteRecursively(framesDir);
                } catch (Exception ignored) {
                }
            }
        }
    }
}
