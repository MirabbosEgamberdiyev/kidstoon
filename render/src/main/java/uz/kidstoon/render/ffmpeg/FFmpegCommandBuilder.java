package uz.kidstoon.render.ffmpeg;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.render.config.RenderProperties;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class FFmpegCommandBuilder {

    private final RenderProperties properties;

    /**
     * Generates a Ken Burns pan & zoom clip from a single still scene image.
     */
    public List<String> buildKenBurnsClipCommand(Path imagePath, int durationSec, Path outputPath) {
        List<String> cmd = new ArrayList<>();
        cmd.add(properties.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-nostats");
        cmd.add("-loglevel");
        cmd.add("error");
        cmd.add("-loop");
        cmd.add("1");
        cmd.add("-t");
        cmd.add(String.valueOf(durationSec));
        cmd.add("-i");
        cmd.add(imagePath.toAbsolutePath().toString());

        // Zoompan filter: slow smooth 25% zoom towards center
        String filter = String.format(
                "scale=4000:-1,zoompan=z='min(zoom+0.0012,1.20)':d=1:x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':s=1920x1080:fps=30"
        );

        cmd.add("-vf");
        cmd.add(filter);
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add("-crf");
        cmd.add(String.valueOf(properties.getCrf()));
        cmd.add("-preset");
        cmd.add(properties.getPreset());
        cmd.add("-threads");
        cmd.add(String.valueOf(properties.getThreads()));
        cmd.add("-t");
        cmd.add(String.valueOf(durationSec));
        cmd.add(outputPath.toAbsolutePath().toString());

        return cmd;
    }

    /**
     * Assembles clips, mixes audio, applies reframing and loudnorm, burns subtitles, and encodes to MP4.
     */
    public List<String> buildAssembleCommand(
            List<Path> clipPaths,
            Path audioPath,
            Path assSubtitlePath,
            VideoFormat format,
            Path outputPath
    ) {
        List<String> cmd = new ArrayList<>();
        cmd.add(properties.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-nostats");
        cmd.add("-loglevel");
        cmd.add("error");

        // Add video clip inputs
        for (Path clip : clipPaths) {
            cmd.add("-i");
            cmd.add(clip.toAbsolutePath().toString());
        }

        // Add audio input
        int audioIndex = clipPaths.size();
        cmd.add("-i");
        cmd.add(audioPath.toAbsolutePath().toString());

        // Build filtergraph
        StringBuilder fg = new StringBuilder();

        // 1. Concat video clips
        for (int i = 0; i < clipPaths.size(); i++) {
            fg.append(String.format("[%d:v]setsar=1,fps=30[v%d]; ", i, i));
        }
        for (int i = 0; i < clipPaths.size(); i++) {
            fg.append(String.format("[v%d]", i));
        }
        fg.append(String.format("concat=n=%d:v=1:a=0[vconcat]; ", clipPaths.size()));

        // 2. Reframing based on format
        String afterReframeTag = "[vframed]";
        if (format == VideoFormat.SHORTS_9_16) {
            // Blurred background + centered scaled foreground for vertical Shorts
            fg.append("[vconcat]split=2[bg][fg]; ")
                    .append("[bg]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,boxblur=25:5[bgblur]; ")
                    .append("[fg]scale=1080:1920:force_original_aspect_ratio=decrease[fgscale]; ")
                    .append("[bgblur][fgscale]overlay=(W-w)/2:(H-h)/2").append(afterReframeTag).append("; ");
        } else if (format == VideoFormat.SQUARE_1_1) {
            // Blurred background + centered scaled foreground for 1:1
            fg.append("[vconcat]split=2[bg][fg]; ")
                    .append("[bg]scale=1080:1080:force_original_aspect_ratio=increase,crop=1080:1080,boxblur=25:5[bgblur]; ")
                    .append("[fg]scale=1080:1080:force_original_aspect_ratio=decrease[fgscale]; ")
                    .append("[bgblur][fgscale]overlay=(W-w)/2:(H-h)/2").append(afterReframeTag).append("; ");
        } else {
            // Standard 16:9 Landscape
            fg.append("[vconcat]scale=1920:1080:force_original_aspect_ratio=decrease,pad=1920:1080:(ow-iw)/2:(oh-ih)/2")
                    .append(afterReframeTag).append("; ");
        }

        // 3. Burn subtitles if available
        String finalVideoTag = afterReframeTag;
        if (assSubtitlePath != null) {
            String escapedAssPath = assSubtitlePath.toAbsolutePath().toString().replace("\\", "/").replace(":", "\\:");
            fg.append(afterReframeTag).append(String.format("ass='%s'[vsub]; ", escapedAssPath));
            finalVideoTag = "[vsub]";
        }

        // 4. Audio Loudness Normalization (EBU R128: -14 LUFS, -1 dBTP, 11 LRA)
        fg.append(String.format("[%d:a]loudnorm=I=-14.0:TP=-1.0:LRA=11.0[anorm]", audioIndex));

        cmd.add("-filter_complex");
        cmd.add(fg.toString());

        cmd.add("-map");
        cmd.add(finalVideoTag);
        cmd.add("-map");
        cmd.add("[anorm]");

        // Codec parameters
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-crf");
        cmd.add(String.valueOf(properties.getCrf()));
        cmd.add("-preset");
        cmd.add(properties.getPreset());
        cmd.add("-threads");
        cmd.add(String.valueOf(properties.getThreads()));
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add("-ar");
        cmd.add("48000");
        cmd.add("-movflags");
        cmd.add("+faststart");
        cmd.add("-shortest");

        cmd.add(outputPath.toAbsolutePath().toString());
        return cmd;
    }

    /**
     * Extracts a sharp representative thumbnail JPEG frame from video.
     */
    public List<String> buildThumbnailCommand(Path videoPath, double timestampSec, Path outputPath) {
        List<String> cmd = new ArrayList<>();
        cmd.add(properties.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-ss");
        cmd.add(String.format("%.2f", timestampSec));
        cmd.add("-i");
        cmd.add(videoPath.toAbsolutePath().toString());
        cmd.add("-vframes");
        cmd.add("1");
        cmd.add("-q:v");
        cmd.add("2");
        cmd.add(outputPath.toAbsolutePath().toString());
        return cmd;
    }

    /**
     * Creates a lightweight 480p preview MP4 for the Admin UI web player.
     */
    public List<String> buildPreviewCommand(Path videoPath, Path outputPath) {
        List<String> cmd = new ArrayList<>();
        cmd.add(properties.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-i");
        cmd.add(videoPath.toAbsolutePath().toString());
        cmd.add("-vf");
        cmd.add("scale=-2:480");
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-crf");
        cmd.add("26");
        cmd.add("-preset");
        cmd.add("faster");
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("96k");
        cmd.add("-movflags");
        cmd.add("+faststart");
        cmd.add(outputPath.toAbsolutePath().toString());
        return cmd;
    }
}
