package uz.kidstoon.render.ffmpeg;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.render.config.RenderProperties;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FFmpegCommandBuilderTest {

    private FFmpegCommandBuilder commandBuilder;
    private RenderProperties properties;

    @BeforeEach
    void setUp() {
        properties = new RenderProperties();
        properties.setFfmpegPath("ffmpeg");
        properties.setCrf(18);
        properties.setPreset("medium");
        commandBuilder = new FFmpegCommandBuilder(properties);
    }

    @Test
    @DisplayName("Should build valid 16:9 Landscape composition command with loudnorm and subtitles")
    void shouldBuildLandscapeAssembleCommand() {
        List<Path> clips = List.of(Path.of("clip1.mp4"), Path.of("clip2.mp4"));
        Path audio = Path.of("final_soundtrack.wav");
        Path assSubtitles = Path.of("subtitles.ass");
        Path output = Path.of("rendered_16_9.mp4");

        List<String> cmd = commandBuilder.buildAssembleCommand(clips, audio, assSubtitles, VideoFormat.LANDSCAPE_16_9, output);

        String fullCommand = String.join(" ", cmd);

        assertThat(cmd.get(0)).isEqualTo("ffmpeg");
        assertThat(fullCommand).contains("-filter_complex");
        assertThat(fullCommand).contains("scale=1920:1080");
        assertThat(fullCommand).contains("loudnorm=I=-14.0:TP=-1.0:LRA=11.0");
        assertThat(fullCommand).contains("ass=");
        assertThat(fullCommand).contains("-c:v libx264");
        assertThat(fullCommand).contains("-c:a aac");
        assertThat(fullCommand).contains("-pix_fmt yuv420p");
        assertThat(fullCommand).contains("-movflags +faststart");
    }

    @Test
    @DisplayName("Should build valid 9:16 Shorts Vertical composition command with blurred background")
    void shouldBuildShortsAssembleCommand() {
        List<Path> clips = List.of(Path.of("scene1.mp4"));
        Path audio = Path.of("audio.wav");
        Path output = Path.of("rendered_shorts.mp4");

        List<String> cmd = commandBuilder.buildAssembleCommand(clips, audio, null, VideoFormat.SHORTS_9_16, output);

        String fullCommand = String.join(" ", cmd);

        assertThat(fullCommand).contains("split=2[bg][fg]");
        assertThat(fullCommand).contains("scale=1080:1920:force_original_aspect_ratio=increase");
        assertThat(fullCommand).contains("boxblur=25:5");
        assertThat(fullCommand).contains("overlay=(W-w)/2:(H-h)/2");
    }

    @Test
    @DisplayName("Should build valid Ken Burns slow pan and zoom command for still images")
    void shouldBuildKenBurnsClipCommand() {
        Path image = Path.of("scene_01.png");
        Path output = Path.of("scene_01_clip.mp4");

        List<String> cmd = commandBuilder.buildKenBurnsClipCommand(image, 5, output);

        String fullCommand = String.join(" ", cmd);

        assertThat(cmd.get(0)).isEqualTo("ffmpeg");
        assertThat(fullCommand).contains("-loop 1");
        assertThat(fullCommand).contains("zoompan=");
        assertThat(fullCommand).contains("s=1920x1080:fps=30");
        assertThat(fullCommand).contains("-c:v libx264");
    }

    @Test
    @DisplayName("Should build valid thumbnail snapshot command with high JPEG quality")
    void shouldBuildThumbnailCommand() {
        Path video = Path.of("final.mp4");
        Path output = Path.of("thumbnail.jpg");

        List<String> cmd = commandBuilder.buildThumbnailCommand(video, 4.5, output);

        String fullCommand = String.join(" ", cmd);

        assertThat(fullCommand).contains("-ss 4.50");
        assertThat(fullCommand).contains("-vframes 1");
        assertThat(fullCommand).contains("-q:v 2");
    }

    @Test
    @DisplayName("Should build valid web preview 480p encoding command")
    void shouldBuildPreviewCommand() {
        Path video = Path.of("final.mp4");
        Path output = Path.of("preview.mp4");

        List<String> cmd = commandBuilder.buildPreviewCommand(video, output);

        String fullCommand = String.join(" ", cmd);

        assertThat(fullCommand).contains("scale=-2:480");
        assertThat(fullCommand).contains("-crf 26");
        assertThat(fullCommand).contains("-b:a 96k");
    }
}
