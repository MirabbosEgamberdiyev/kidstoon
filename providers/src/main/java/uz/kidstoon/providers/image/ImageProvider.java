package uz.kidstoon.providers.image;

import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

public interface ImageProvider {

    String getProviderName();

    ImageGenerationResult generateImage(ImagePromptRequest request);
}
