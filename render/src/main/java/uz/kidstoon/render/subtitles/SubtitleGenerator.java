package uz.kidstoon.render.subtitles;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.VideoFormat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Component
public class SubtitleGenerator {

    /**
     * Generates an Advanced SubStation Alpha (.ass) file with karaoke syllable/word timing.
     */
    public Path generateAssSubtitles(JsonNode rootNode, VideoFormat format, Path outputPath) throws IOException {
        StringBuilder sb = new StringBuilder();

        int playResX = format.getWidth();
        int playResY = format.getHeight();
        int marginV = format == VideoFormat.SHORTS_9_16 ? 260 : 70; // High margin for Shorts to clear UI buttons
        int fontSize = format == VideoFormat.SHORTS_9_16 ? 64 : 48;

        sb.append("[Script Info]\n")
                .append("Title: KidsToon Studio Karaoke\n")
                .append("ScriptType: v4.00+\n")
                .append("WrapStyle: 0\n")
                .append("PlayResX: ").append(playResX).append("\n")
                .append("PlayResY: ").append(playResY).append("\n")
                .append("ScaledBorderAndShadow: yes\n\n");

        sb.append("[V4+ Styles]\n")
                .append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
                .append("Style: KidsKaraoke,Arial,").append(fontSize).append(",&H00FFFFFF,&H0000FFFF,&H00111111,&H80000000,1,0,0,0,100,100,0,0,1,4,2,2,40,40,").append(marginV).append(",1\n\n");

        sb.append("[Events]\n")
                .append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n");

        JsonNode scenes = rootNode.path("scenes");
        if (scenes.isArray()) {
            for (JsonNode scene : scenes) {
                double startSec = scene.path("startSec").asDouble();
                double endSec = scene.path("endSec").asDouble();
                JsonNode lines = scene.path("lyricLines");

                if (lines.isArray() && !lines.isEmpty()) {
                    double lineDuration = (endSec - startSec) / lines.size();
                    for (int j = 0; j < lines.size(); j++) {
                        double lineStart = startSec + j * lineDuration;
                        double lineEnd = lineStart + lineDuration;
                        String text = lines.get(j).asText().trim();

                        if (!text.isEmpty()) {
                            String karaokeText = buildKaraokeWords(text, lineDuration);
                            sb.append("Dialogue: 0,")
                                    .append(formatAssTime(lineStart)).append(",")
                                    .append(formatAssTime(lineEnd)).append(",")
                                    .append("KidsKaraoke,,0,0,0,,")
                                    .append(karaokeText).append("\n");
                        }
                    }
                }
            }
        }

        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, sb.toString(), StandardCharsets.UTF_8);
        return outputPath;
    }

    /**
     * Generates a clean standard .srt file for YouTube captions upload.
     */
    public Path generateSrtSubtitles(JsonNode rootNode, Path outputPath) throws IOException {
        StringBuilder sb = new StringBuilder();
        int counter = 1;

        JsonNode scenes = rootNode.path("scenes");
        if (scenes.isArray()) {
            for (JsonNode scene : scenes) {
                double startSec = scene.path("startSec").asDouble();
                double endSec = scene.path("endSec").asDouble();
                JsonNode lines = scene.path("lyricLines");

                if (lines.isArray() && !lines.isEmpty()) {
                    double lineDuration = (endSec - startSec) / lines.size();
                    for (int j = 0; j < lines.size(); j++) {
                        double lineStart = startSec + j * lineDuration;
                        double lineEnd = lineStart + lineDuration;
                        String text = lines.get(j).asText().trim();

                        if (!text.isEmpty()) {
                            sb.append(counter++).append("\n")
                                    .append(formatSrtTime(lineStart)).append(" --> ").append(formatSrtTime(lineEnd)).append("\n")
                                    .append(text).append("\n\n");
                        }
                    }
                }
            }
        }

        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, sb.toString(), StandardCharsets.UTF_8);
        return outputPath;
    }

    private String buildKaraokeWords(String line, double durationSec) {
        String sanitized = line.replaceAll("\\s+", " ").trim();
        if (sanitized.isEmpty()) {
            return "";
        }
        String[] words = sanitized.split(" ");

        int totalCentiseconds = (int) Math.round(durationSec * 100);
        int perWordCenti = Math.max(10, totalCentiseconds / words.length);

        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            sb.append("{\\k").append(perWordCenti).append("}").append(escapeAssText(word)).append(" ");
        }
        return sb.toString().trim();
    }

    private String escapeAssText(String text) {
        return text
                .replace("\\", "\\\\")
                .replace("{", "\\{")
                .replace("}", "\\}")
                .replace("\r\n", "\\N")
                .replace("\n", "\\N")
                .replace("\r", "\\N");
    }

    private String formatAssTime(double seconds) {
        int h = (int) (seconds / 3600);
        int m = (int) ((seconds % 3600) / 60);
        int s = (int) (seconds % 60);
        int cs = (int) Math.round((seconds - Math.floor(seconds)) * 100);
        return String.format("%d:%02d:%02d.%02d", h, m, s, cs);
    }

    private String formatSrtTime(double seconds) {
        int h = (int) (seconds / 3600);
        int m = (int) ((seconds % 3600) / 60);
        int s = (int) (seconds % 60);
        int ms = (int) Math.round((seconds - Math.floor(seconds)) * 1000);
        return String.format("%02d:%02d:%02d,%03d", h, m, s, ms);
    }
}
