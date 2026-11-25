package uz.kidstoon.youtube.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "kidstoon.youtube")
public class YouTubeProperties {

    private String clientId;
    private String clientSecret;
    private String redirectUri = "http://localhost:8080/api/youtube/oauth/callback";
    private int uploadChunkSizeMb = 8;
    private boolean antiDuplicationGuard = true;
    private String defaultPublishMode = "REQUIRE_APPROVAL";
    private int maxUploadsPerChannelPerDay = 10;
    private QuotaConfig quota = new QuotaConfig();

    @Getter
    @Setter
    public static class QuotaConfig {
        private int dailyLimitPerProject = 10000;
        private Map<String, Integer> methodCosts = new HashMap<>(Map.ofEntries(
                Map.entry("videos.insert", 1600),
                Map.entry("videos.list", 1),
                Map.entry("videos.update", 50),
                Map.entry("videos.delete", 50),
                Map.entry("thumbnails.set", 50),
                Map.entry("captions.insert", 400),
                Map.entry("captions.list", 50),
                Map.entry("captions.update", 450),
                Map.entry("playlists.insert", 50),
                Map.entry("playlistItems.insert", 50),
                Map.entry("channels.list", 1),
                Map.entry("commentThreads.list", 1),
                Map.entry("comments.setModerationStatus", 50),
                Map.entry("comments.insert", 50)
        ));
    }
}
