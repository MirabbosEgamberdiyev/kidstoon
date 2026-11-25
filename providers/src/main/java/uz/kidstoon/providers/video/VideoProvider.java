package uz.kidstoon.providers.video;

import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;

public interface VideoProvider {

    String getProviderName();

    VideoGenerationResult generateVideoClip(VideoPromptRequest request);
}
