package uz.kidstoon.providers.llm;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@Service("mockLlmProvider")
@Profile({"local", "test"})
public class MockLlmProvider implements LlmProvider {

    @Override
    public String getProviderName() {
        return "MOCK_LLM";
    }

    @Override
    public ScriptGenerationResult generateScript(ScriptPromptRequest request) {
        log.info("MockLlmProvider generating deterministic sample script for topic: '{}'", request.getTopic());
        return ScriptGenerationResult.builder()
                .jsonPayload(getSampleValidScriptJson())
                .validated(true)
                .schemaVersion("1.0")
                .costUsd(BigDecimal.ZERO)
                .promptTokens(100)
                .candidateTokens(400)
                .build();
    }

    @Override
    public VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn) {
        return VisionQcResult.builder()
                .passed(true)
                .score(98)
                .charactersPresentAndAccurate(true)
                .noTextOrWatermark(true)
                .kidSafe(true)
                .feedback("Mock QC passed perfectly")
                .build();
    }

    @Override
    public ModerationResult moderateContent(String text) {
        return ModerationResult.builder()
                .safe(true)
                .containsBrandOrCopyright(false)
                .containsScaryOrViolentContent(false)
                .flaggedTerms(List.of())
                .reason("Mock moderation approved")
                .build();
    }

    @Override
    public AiTextGenerationResult generateText(String systemInstruction, String userPrompt) {
        return AiTextGenerationResult.builder()
                .text("Mock Gemini response for: " + (userPrompt != null ? userPrompt : ""))
                .modelUsed("mock-llm")
                .promptTokens(20)
                .candidateTokens(12)
                .totalTokens(32)
                .latencyMs(1L)
                .costUsd(BigDecimal.ZERO)
                .build();
    }

    public static String getSampleValidScriptJson() {
        return """
                {
                  "title": "Quvnoq Traktor va Do'stlari",
                  "logline": "Kichkintoy qizil traktor dalada do'stlariga yordam berib, quvnoq qo'shiq kuylaydi",
                  "targetAge": "2-6",
                  "characters": [
                    {
                      "name": "Traktor Voy",
                      "visualDescriptionEn": "Cute little red cartoon tractor with big cheerful expressive cartoon eyes on windshield, smiling grill, yellow wheels, friendly Pixar 3D style",
                      "personality": "Helpful, energetic, always singing"
                    },
                    {
                      "name": "Qo'zichoq Qorvoy",
                      "visualDescriptionEn": "Fluffy white little cartoon baby lamb with soft curly wool, tiny pink ears, big curious blue eyes, Pixar 3D style",
                      "personality": "Playful, gentle, loves dancing"
                    }
                  ],
                  "song": {
                    "languageCode": "uz",
                    "lyrics": "[Intro]\\nVrum-vrum, bip-bip!\\nKeling birga kuylaymiz!\\n\\n[Verse 1]\\nDalada yuradi qizil traktor,\\nUning ismi quvnoq Voy traktor!\\nG'ildiraklar aylanar: vrum-vrum-vrum,\\nKichkintoylar quvonar: gum-gum-gum!\\n\\n[Chorus]\\nTraktor Voy, quvnoq do'stimiz!\\nBip-bip-bip, chalinar ovozimiz!\\nTraktor Voy, quvnoq do'stimiz!\\nLa-la-la, quvonar qalbimiz!\\n\\n[Verse 2]\\nQo'zichoq sakraydi maysalar uzra:\\nBaa-baa-baa deb kuylaydi birga!\\nQuyosh charaqlab kular osmonda,\\nBarcha do'stlar jamdir shu ondayam!\\n\\n[Chorus]\\nTraktor Voy, quvnoq do'stimiz!\\nBip-bip-bip, chalinar ovozimiz!\\nTraktor Voy, quvnoq do'stimiz!\\nLa-la-la, quvonar qalbimiz!\\n\\n[Outro]\\nVrum-vrum, hayr do'stlar!\\nBip-bip!",
                    "musicStyleEn": "Joyful acoustic nursery rhyme with warm marimba, bright whistling and playful clapping",
                    "bpm": 115,
                    "key": "C Major"
                  ],
                  "scenes": [
                    {
                      "index": 1,
                      "startSec": 0.0,
                      "endSec": 10.0,
                      "lyricLines": ["Vrum-vrum, bip-bip!", "Keling birga kuylaymiz!"],
                      "imagePromptEn": "Cute little red cartoon tractor with big cheerful expressive cartoon eyes on windshield, smiling grill, yellow wheels, friendly Pixar 3D style driving into a lush green sunny cartoon farm field under a smiling morning sun",
                      "motionPromptEn": "Cute red tractor bounces happily on green hill, exhaust puffs cartoon smoke hearts",
                      "characters": ["Traktor Voy"]
                    },
                    {
                      "index": 2,
                      "startSec": 10.0,
                      "endSec": 20.0,
                      "lyricLines": ["Dalada yuradi qizil traktor,", "Uning ismi quvnoq Voy traktor!", "G'ildiraklar aylanar: vrum-vrum-vrum,"],
                      "imagePromptEn": "Cute little red cartoon tractor with big cheerful expressive cartoon eyes on windshield, smiling grill, yellow wheels, friendly Pixar 3D style rolling wheels rolling forward on clean path",
                      "motionPromptEn": "Camera tracks beside tractor wheels spinning happily",
                      "characters": ["Traktor Voy"]
                    },
                    {
                      "index": 3,
                      "startSec": 20.0,
                      "endSec": 32.0,
                      "lyricLines": ["Traktor Voy, quvnoq do'stimiz!", "Bip-bip-bip, chalinar ovozimiz!"],
                      "imagePromptEn": "Cute little red cartoon tractor with big cheerful expressive cartoon eyes on windshield, smiling grill, yellow wheels, friendly Pixar 3D style meeting a fluffy white cartoon baby lamb with soft curly wool and pink ears near a wooden fence",
                      "motionPromptEn": "Tractor honks joyfully and baby lamb jumps with happiness",
                      "characters": ["Traktor Voy", "Qo'zichoq Qorvoy"]
                    },
                    {
                      "index": 4,
                      "startSec": 32.0,
                      "endSec": 45.0,
                      "lyricLines": ["Qo'zichoq sakraydi maysalar uzra:", "Baa-baa-baa deb kuylaydi birga!"],
                      "imagePromptEn": "Fluffy white little cartoon baby lamb with soft curly wool, tiny pink ears, big curious blue eyes, Pixar 3D style dancing in flower meadow",
                      "motionPromptEn": "Fluffy lamb hops lightly left and right in rhythm",
                      "characters": ["Qo'zichoq Qorvoy"]
                    },
                    {
                      "index": 5,
                      "startSec": 45.0,
                      "endSec": 55.0,
                      "lyricLines": ["Traktor Voy, quvnoq do'stimiz!", "La-la-la, quvonar qalbimiz!"],
                      "imagePromptEn": "Cute little red cartoon tractor with big cheerful expressive cartoon eyes on windshield, smiling grill, yellow wheels, friendly Pixar 3D style and Fluffy white little cartoon baby lamb with soft curly wool celebrating together under a rainbow",
                      "motionPromptEn": "Characters dance together in sync with musical notes floating",
                      "characters": ["Traktor Voy", "Qo'zichoq Qorvoy"]
                    },
                    {
                      "index": 6,
                      "startSec": 55.0,
                      "endSec": 60.0,
                      "lyricLines": ["Vrum-vrum, hayr do'stlar!", "Bip-bip!"],
                      "imagePromptEn": "Cute little red cartoon tractor waving front wheel at camera with beautiful sunset on cartoon farm, Pixar 3D style",
                      "motionPromptEn": "Tractor waves wheel goodbye as camera gently pulls back",
                      "characters": ["Traktor Voy"]
                    }
                  ],
                  "youtube": {
                    "perLanguage": [
                      {
                        "languageCode": "uz",
                        "title": "Quvnoq Traktor Voy | Bolalar Uchun Musiqiy Multfilm",
                        "description": "Kichkintoylar uchun yangi quvnoq bolalar multfilmi va qo'shig'i! Biz bilan birga kuylang va raqsga tushing!\\n\\nKidsToon Studio - eng sevimli multfilmlar kanali.",
                        "tags": ["bolalar multfilmi", "traktor voy", "bolalar qushigi", "multfilm uzbek", "tarbiyaviy multfilm"],
                        "hashtags": ["#multfilm", "#bolalar", "#traktor"]
                      }
                    ]
                  },
                  "safety": {
                    "containsBrandOrCharacterNames": false,
                    "notes": "100% original preschool content. Verified child-safe."
                  }
                }
                """;
    }
}
