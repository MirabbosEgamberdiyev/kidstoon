package uz.kidstoon.youtube.client;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtubeAnalytics.v2.YouTubeAnalytics;
import org.springframework.stereotype.Component;

@Component
public class YouTubeServiceFactory {

    public YouTube createYouTubeClient(String accessToken) {
        try {
            return new YouTube.Builder(
                    GoogleNetHttpTransport.newTrustedTransport(),
                    GsonFactory.getDefaultInstance(),
                    request -> request.getHeaders().setAuthorization("Bearer " + accessToken)
            ).setApplicationName("KidsToon-Studio").build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize YouTube client", e);
        }
    }

    public YouTubeAnalytics createAnalyticsClient(String accessToken) {
        try {
            return new YouTubeAnalytics.Builder(
                    GoogleNetHttpTransport.newTrustedTransport(),
                    GsonFactory.getDefaultInstance(),
                    request -> request.getHeaders().setAuthorization("Bearer " + accessToken)
            ).setApplicationName("KidsToon-Studio").build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize YouTube Analytics client", e);
        }
    }
}
