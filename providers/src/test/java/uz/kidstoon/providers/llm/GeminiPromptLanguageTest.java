package uz.kidstoon.providers.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiPromptLanguageTest {

    private final GeminiLlmProvider provider = new GeminiLlmProvider(
            WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper());

    private static ScriptPromptRequest req(String... langs) {
        return ScriptPromptRequest.builder().topic("Happy bunny").languages(List.of(langs)).durationSec(60).build();
    }

    @Test
    void userPromptNamesTheChosenLanguage() {
        assertThat(provider.buildUserPrompt(req("ru"))).contains("in: Russian (ru)");
        assertThat(provider.buildUserPrompt(req("en"))).contains("in: English (en)");
        assertThat(provider.buildUserPrompt(req("uz"))).contains("in: Uzbek, Latin script (uz)");
        assertThat(provider.buildUserPrompt(req("uz", "ru"))).contains("Uzbek, Latin script (uz), Russian (ru)");
        assertThat(provider.buildUserPrompt(req("ru-RU"))).contains("in: Russian (ru)");
    }

    @Test
    void defaultsToUzbekWhenNoLanguageGiven() {
        ScriptPromptRequest none = ScriptPromptRequest.builder().topic("t").durationSec(30).build();
        assertThat(provider.buildUserPrompt(none)).contains("Uzbek, Latin script (uz)");
    }

    @Test
    void systemPromptRequiresViewerFacingTextInChosenLanguage() {
        String system = provider.buildSystemPrompt(req("ru"));
        assertThat(system).contains("OUTPUT LANGUAGE").contains("YouTube title/description/tags/hashtags")
                .contains("exactly one entry per requested language code");
    }
}
