package uz.kidstoon.providers.schema;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptSchemaValidatorTest {

    private ScriptSchemaValidator validator;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        validator = new ScriptSchemaValidator(objectMapper);
        validator.init();
    }

    @Test
    @DisplayName("Should successfully validate a well-formed KidsToon script JSON against script.v1.json")
    void shouldValidateValidScriptJson() {
        String validJson = """
                {
                  "title": "Qo‘zivoy va Sehrli Kamalak",
                  "logline": "Kichkina qo‘zivoy yomg‘irdan keyin kamalak ranglarini o‘rganadi.",
                  "targetAge": "2-4",
                  "characters": [
                    {
                      "name": "Qo‘zivoy",
                      "visualDescriptionEn": "A cute cheerful fluffy white lamb wearing a bright red wool scarf standing in a green meadow",
                      "personality": "Quvnoq va mehribon"
                    }
                  ],
                  "song": {
                    "languageCode": "uz",
                    "lyrics": "[Intro]\\nSalom do‘stlar!\\n[Verse 1]\\nYomg‘ir tindi, qarang osmonga!\\n[Chorus]\\nKamalak jilvalanar har yonda!\\n[Verse 2]\\nQizil, sariq, yashil, ko‘k!\\n[Chorus]\\nKamalak jilvalanar har yonda!\\n[Outro]\\nQanday go‘zal dunyo!",
                    "musicStyleEn": "Upbeat Children Nursery Rhyme",
                    "bpm": 110,
                    "key": "C Major"
                  },
                  "scenes": [
                    {
                      "index": 1,
                      "startSec": 0.0,
                      "endSec": 15.0,
                      "lyricLines": ["Salom do‘stlar!"],
                      "imagePromptEn": "Cute white fluffy lamb greeting little viewers in a blooming sunny meadow, soft 2D pastel cartoon style",
                      "motionPromptEn": "Slow pan right across the meadow while lamb waves hello",
                      "characters": ["Qo‘zivoy"]
                    },
                    {
                      "index": 2,
                      "startSec": 15.0,
                      "endSec": 30.0,
                      "lyricLines": ["Yomg‘ir tindi, qarang osmonga!"],
                      "imagePromptEn": "Fluffy lamb looking up at clearing sky with gentle raindrops glittering on fresh green leaves",
                      "motionPromptEn": "Camera tilts up towards the brightening morning sky",
                      "characters": ["Qo‘zivoy"]
                    },
                    {
                      "index": 3,
                      "startSec": 30.0,
                      "endSec": 45.0,
                      "lyricLines": ["Kamalak jilvalanar har yonda!"],
                      "imagePromptEn": "Magnificent vibrant rainbow appearing across the horizon with beautiful pastel red yellow blue arcs",
                      "motionPromptEn": "Smooth zoom in on the colorful rainbow arches",
                      "characters": ["Qo‘zivoy"]
                    },
                    {
                      "index": 4,
                      "startSec": 45.0,
                      "endSec": 60.0,
                      "lyricLines": ["Qanday go‘zal dunyo!"],
                      "imagePromptEn": "Fluffy lamb jumping joyfully under the colorful rainbow surrounded by floating pastel soap bubbles",
                      "motionPromptEn": "Slow pull back showing wide landscape under the rainbow",
                      "characters": ["Qo‘zivoy"]
                    }
                  ],
                  "youtube": {
                    "perLanguage": [
                      {
                        "languageCode": "uz",
                        "title": "Qo‘zivoy va Sehrli Kamalak — Bolalar uchun qo‘shiq",
                        "description": "Kichkintoylar uchun yangi musiqiy multfilm. Ranglarni birga o‘rganamiz!",
                        "tags": ["kidstoon", "bolalar", "multfilm", "kamalak"],
                        "hashtags": ["#kidstoon", "#bolalar", "#kamalak"]
                      }
                    ]
                  },
                  "safety": {
                    "containsBrandOrCharacterNames": false,
                    "notes": "Original script free of trademarked characters, compliant with COPPA and Made for Kids guidelines"
                  }
                }
                """;

        List<String> errors = validator.validate(validJson, 60);
        assertThat(errors).isEmpty();
    }

    @Test
    @DisplayName("Should detect timeline gaps or invalid duration exceeding tolerance")
    void shouldFailOnNonContiguousScenes() {
        String gapJson = """
                {
                  "title": "Uzilishli ertak",
                  "logline": "Tavsif",
                  "targetAge": "2-4",
                  "characters": [
                    {
                      "name": "Qo‘zivoy",
                      "visualDescriptionEn": "Cute white fluffy lamb in green field",
                      "personality": "Quvnoq"
                    }
                  ],
                  "song": {
                    "languageCode": "uz",
                    "lyrics": "Lirika",
                    "musicStyleEn": "Nursery",
                    "bpm": 100,
                    "key": "C"
                  },
                  "scenes": [
                    {
                      "index": 1,
                      "startSec": 0.0,
                      "endSec": 10.0,
                      "lyricLines": ["Salom"],
                      "imagePromptEn": "Scene 1 cute fluffy lamb in cartoon meadow style",
                      "motionPromptEn": "Camera pans right",
                      "characters": ["Qo‘zivoy"]
                    },
                    {
                      "index": 2,
                      "startSec": 18.0,
                      "endSec": 30.0,
                      "lyricLines": ["Salom 2"],
                      "imagePromptEn": "Scene 2 cute fluffy lamb in cartoon meadow style",
                      "motionPromptEn": "Camera pans right",
                      "characters": ["Qo‘zivoy"]
                    }
                  ],
                  "youtube": {
                    "perLanguage": []
                  },
                  "safety": {
                    "containsBrandOrCharacterNames": false,
                    "notes": "None"
                  }
                }
                """;

        List<String> errors = validator.validate(gapJson, 30);
        assertThat(errors).anyMatch(e -> e.contains("does not connect smoothly"));

        assertThatThrownBy(() -> validator.validateOrThrow(gapJson, 30))
                .isInstanceOf(KidsToonException.class)
                .satisfies(e -> {
                    KidsToonException kte = (KidsToonException) e;
                    assertThat(kte.getErrorCode()).isEqualTo(ErrorCode.SCRIPT_VALIDATION_FAILED);
                });
    }

    @Test
    @DisplayName("Should detect malformed JSON syntax")
    void shouldFailOnMalformedJson() {
        String badJson = "{ invalid json without quotes: 123 ";
        List<String> errors = validator.validate(badJson, 30);
        assertThat(errors).anyMatch(e -> e.contains("Malformed JSON"));
    }
}
