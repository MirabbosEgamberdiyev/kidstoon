package uz.kidstoon.render.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "kidstoon.render")
public class RenderProperties {

    private String ffmpegPath = "ffmpeg";
    private String ffprobePath = "ffprobe";
    private int threads = 2;
    private int maxConcurrentRenders = 2;
    private int playwrightPoolSize = 2;
    private int crf = 18;
    private String preset = "medium";
    private int shortsMaxSec = 60;
    private String fallbackMode = "KEN_BURNS";
    private int timeoutMinutes = 15;
}
