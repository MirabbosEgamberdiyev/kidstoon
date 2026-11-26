package uz.kidstoon.providers.llm;

import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;

public interface LlmProvider {

    default String getProviderName() {
        return "LLM";
    }

    ScriptGenerationResult generateScript(ScriptPromptRequest request);

    VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn);

    ModerationResult moderateContent(String text);

    default ModerationResult moderateContentWithAi(String text) {
        return moderateContent(text);
    }

    default AiTextGenerationResult generateText(String systemInstruction, String userPrompt) {
        throw new UnsupportedOperationException("Text generation is not implemented by " + getProviderName());
    }
}
