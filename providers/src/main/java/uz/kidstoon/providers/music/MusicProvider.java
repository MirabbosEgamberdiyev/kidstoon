package uz.kidstoon.providers.music;

import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;

public interface MusicProvider {

    String getProviderName();

    MusicGenerationResult generateMusic(MusicPromptRequest request);
}
