package uz.kidstoon.providers.guard;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.ModerationResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContentSafetyGuardTest {

    private ContentSafetyGuard guard;

    @BeforeEach
    void setUp() {
        guard = new ContentSafetyGuard();
    }

    @Test
    @DisplayName("Wholesome educational toddler topics must pass content safety check")
    void testSafeContentPasses() {
        String safeText = "A cute little tractor helping forest animals harvest sweet apples in autumn";
        ModerationResult result = guard.checkContent(safeText);

        assertThat(result.isSafe()).isTrue();
        assertThat(result.getFlaggedTerms()).isEmpty();
        assertThat(result.getCategory()).isEqualTo("NONE");
        assertThatCode(() -> guard.validateOrThrow(safeText)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Copyrighted cartoon characters must be blocked with clear explanation")
    void testCopyrightedCharactersBlocked() {
        String unsafeText = "Mickey Mouse and Peppa Pig riding a magic carpet with Spider-Man";
        ModerationResult result = guard.checkContent(unsafeText);

        assertThat(result.isSafe()).isFalse();
        assertThat(result.isContainsBrandOrCopyright()).isTrue();
        assertThat(result.getCategory()).isEqualTo("COPYRIGHT");
        assertThat(result.getExplanation()).contains("copyrighted characters");
        assertThat(result.getFlaggedTerms()).anyMatch(t -> t.contains("peppa pig"));

        assertThatThrownBy(() -> guard.validateOrThrow(unsafeText))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("KidsToon Studio only generates original characters");
    }

    @Test
    @DisplayName("Violent and scary themes must be blocked with kid-safe explanation")
    void testViolentAndScaryBlocked() {
        String unsafeText = "A scary ghost and a blood thirsty monster fighting with a knife";
        ModerationResult result = guard.checkContent(unsafeText);

        assertThat(result.isSafe()).isFalse();
        assertThat(result.isContainsScaryOrViolentContent()).isTrue();
        assertThat(result.getCategory()).isEqualTo("VIOLENCE_OR_DANGER");
        assertThat(result.getExplanation()).contains("wholesome, gentle, and age-appropriate");

        assertThatThrownBy(() -> guard.validateOrThrow(unsafeText))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("strictly wholesome");
    }

    @Test
    @DisplayName("Commercial brands must be blocked")
    void testCommercialBrandsBlocked() {
        String unsafeText = "Eating McDonalds burgers while drinking Coca Cola";
        ModerationResult result = guard.checkContent(unsafeText);

        assertThat(result.isSafe()).isFalse();
        assertThat(result.getExplanation()).contains("commercial brand trademarks");
    }

    @Test
    @DisplayName("Real people and celebrities must be blocked")
    void testRealPeopleBlocked() {
        String unsafeText = "Elon Musk playing football with Cristiano Ronaldo";
        ModerationResult result = guard.checkContent(unsafeText);

        assertThat(result.isSafe()).isFalse();
        assertThat(result.getExplanation()).contains("Real individuals cannot be depicted");
    }
}
