package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScriptPromptRequest {
    private String topic;
    private List<String> languages;
    private int durationSec;
    private String styleName;
    private String styleSuffix;
    private String negativePrompt;
    private String musicStyle;
    private List<CharacterPromptContext> existingCharacters;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CharacterPromptContext {
        private String name;
        private String visualDescriptionEn;
    }
}
