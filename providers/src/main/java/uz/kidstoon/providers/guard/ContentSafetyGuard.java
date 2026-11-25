package uz.kidstoon.providers.guard;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.ModerationResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Slf4j
@Component
public class ContentSafetyGuard {

    private static final Set<String> COPYRIGHTED_CHARACTERS = Set.of(
            "disney", "mickey mouse", "minnie mouse", "donald duck", "frozen", "elsa", "anna",
            "spider-man", "spiderman", "batman", "superman", "iron man", "hulk", "avengers",
            "peppa pig", "paw patrol", "bluey", "cocomelon", "baby shark", "pokemon", "pikachu",
            "barbie", "spongebob", "minions", "shrek", "dora", "teletubbies", "lego",
            "fortnite", "minecraft", "roblox", "sonic", "mario", "luigi"
    );

    private static final Set<String> COMMERCIAL_BRANDS = Set.of(
            "mcdonalds", "mcdonald's", "coca cola", "coca-cola", "pepsi", "starbucks",
            "apple", "iphone", "ipad", "nike", "adidas", "gucci", "amazon", "netflix",
            "youtube", "tiktok", "instagram", "facebook"
    );

    private static final Set<String> REAL_PEOPLE_AND_CELEBRITIES = Set.of(
            "elon musk", "donald trump", "joe biden", "putin", "zelensky",
            "cristiano ronaldo", "ronaldo", "messi", "mrbeast", "kardashian"
    );

    private static final Set<String> VIOLENT_AND_DANGEROUS = Set.of(
            "blood", "kill", "die", "death", "murder", "gun", "knife", "pistol", "rifle",
            "bomb", "weapon", "fight", "horror", "monster", "scary", "ghost", "demon",
            "vampire", "zombie", "nightmare", "bite", "burn", "fire", "socket", "poison",
            "toxic", "strangle", "choke", "suicide", "kidnap", "stranger", "hurt", "scream", "pain"
    );

    private static final Set<String> ADULT_AND_SUBSTANCES = Set.of(
            "drug", "alcohol", "beer", "vodka", "wine", "smoke", "cigarette", "vape",
            "weed", "cannabis", "sex", "nude", "naked", "porno", "nsfw"
    );

    public ModerationResult checkContent(String text) {
        if (text == null || text.isBlank()) {
            return ModerationResult.builder()
                    .safe(true)
                    .category("NONE")
                    .flaggedTerms(List.of())
                    .reason("Passed")
                    .explanation("Content is safe for children.")
                    .build();
        }

        String lower = text.toLowerCase();
        List<String> flagged = new ArrayList<>();
        boolean brandOrCopyright = false;
        boolean violentOrScary = false;
        String dominantCategory = "NONE";

        // 1. Check Copyrighted Characters
        for (String item : COPYRIGHTED_CHARACTERS) {
            if (containsWord(lower, item)) {
                flagged.add("COPYRIGHT:" + item);
                brandOrCopyright = true;
                dominantCategory = "COPYRIGHT";
            }
        }

        // 2. Check Commercial Brands
        for (String item : COMMERCIAL_BRANDS) {
            if (containsWord(lower, item)) {
                flagged.add("BRAND:" + item);
                brandOrCopyright = true;
                if ("NONE".equals(dominantCategory)) dominantCategory = "BRAND";
            }
        }

        // 3. Check Real People
        for (String item : REAL_PEOPLE_AND_CELEBRITIES) {
            if (containsWord(lower, item)) {
                flagged.add("CELEBRITY:" + item);
                brandOrCopyright = true;
                if ("NONE".equals(dominantCategory)) dominantCategory = "REAL_PERSON";
            }
        }

        // 4. Check Violent and Dangerous terms
        for (String item : VIOLENT_AND_DANGEROUS) {
            if (containsWord(lower, item)) {
                flagged.add("VIOLENCE_OR_DANGER:" + item);
                violentOrScary = true;
                dominantCategory = "VIOLENCE_OR_DANGER";
            }
        }

        // 5. Check Adult and Substances
        for (String item : ADULT_AND_SUBSTANCES) {
            if (containsWord(lower, item)) {
                flagged.add("ADULT_OR_SUBSTANCE:" + item);
                violentOrScary = true;
                dominantCategory = "ADULT_CONTENT";
            }
        }

        boolean isSafe = flagged.isEmpty();
        String reason = isSafe ? "Passed" : "Flagged terms: " + String.join(", ", flagged);
        String explanation = isSafe ? "Content is safe for children." : buildUserFriendlyExplanation(dominantCategory, flagged);

        if (!isSafe) {
            log.warn("Content safety violation: category={}, flagged={}", dominantCategory, flagged);
        }

        return ModerationResult.builder()
                .safe(isSafe)
                .containsBrandOrCopyright(brandOrCopyright)
                .containsScaryOrViolentContent(violentOrScary)
                .category(dominantCategory)
                .flaggedTerms(flagged)
                .reason(reason)
                .explanation(explanation)
                .build();
    }

    public void validateOrThrow(String text) {
        ModerationResult result = checkContent(text);
        if (!result.isSafe()) {
            throw new KidsToonException(ErrorCode.PROMPT_SAFETY_VIOLATION, result.getExplanation());
        }
    }

    private String buildUserFriendlyExplanation(String category, List<String> flaggedTerms) {
        return switch (category) {
            case "COPYRIGHT" ->
                "Content contains copyrighted characters (" + String.join(", ", flaggedTerms) +
                "). KidsToon Studio only generates original characters to keep your channel compliant and strike-free.";
            case "BRAND" ->
                "Content mentions commercial brand trademarks (" + String.join(", ", flaggedTerms) +
                "). Commercial brands cannot be used in generated musical cartoons.";
            case "REAL_PERSON" ->
                "Content references real people or public figures (" + String.join(", ", flaggedTerms) +
                "). Real individuals cannot be depicted in cartoon videos.";
            case "VIOLENCE_OR_DANGER" ->
                "Content contains violent, dangerous, or frightening themes (" + String.join(", ", flaggedTerms) +
                "). All animations must be strictly wholesome, gentle, and age-appropriate for young children (ages 2-8).";
            case "ADULT_CONTENT" ->
                "Content contains prohibited adult themes or substance references (" + String.join(", ", flaggedTerms) +
                "). Such content is strictly forbidden on KidsToon Studio.";
            default ->
                "Content safety check failed: " + String.join(", ", flaggedTerms);
        };
    }

    private boolean containsWord(String text, String word) {
        String regex = "\\b" + Pattern.quote(word) + "\\b";
        return Pattern.compile(regex).matcher(text).find();
    }
}
