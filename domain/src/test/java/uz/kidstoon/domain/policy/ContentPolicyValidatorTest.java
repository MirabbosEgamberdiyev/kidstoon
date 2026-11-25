package uz.kidstoon.domain.policy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.ContentDenylist;
import uz.kidstoon.domain.repository.ContentDenylistRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentPolicyValidatorTest {

    @Mock
    private ContentDenylistRepository denylistRepository;

    private ContentPolicyValidator validator;

    @BeforeEach
    void setUp() {
        validator = new ContentPolicyValidator(denylistRepository);
    }

    @Test
    void validateContent_CleanContent_PassesSuccessfully() {
        when(denylistRepository.findAll()).thenReturn(List.of(
                ContentDenylist.builder().term("mickey mouse").category("TRADEMARK").severity("BLOCK").reason("Disney").build(),
                ContentDenylist.builder().term("elsa").category("TRADEMARK").severity("BLOCK").reason("Disney").build()
        ));

        assertThatCode(() -> validator.validateContent("Quvnoq quyosh va kichkina maymuncha haqida ertak", "Topic"))
                .doesNotThrowAnyException();
    }

    @Test
    void validateContent_BlockedTrademark_ThrowsSafetyViolation() {
        when(denylistRepository.findAll()).thenReturn(List.of(
                ContentDenylist.builder().term("mickey mouse").category("TRADEMARK").severity("BLOCK").reason("Disney trademark").build()
        ));

        assertThatThrownBy(() -> validator.validateContent("Fun Mickey Mouse adventures for kids", "Script"))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> {
                    KidsToonException kte = (KidsToonException) ex;
                    assertThat(kte.getErrorCode()).isEqualTo(ErrorCode.PROMPT_SAFETY_VIOLATION);
                });
    }

    @Test
    void validateContent_WarningTerm_DoesNotThrow() {
        when(denylistRepository.findAll()).thenReturn(List.of(
                ContentDenylist.builder().term("frozen").category("TRADEMARK").severity("WARN").reason("Context dependent").build()
        ));

        assertThatCode(() -> validator.validateContent("Frozen winter wonderland song", "Title"))
                .doesNotThrowAnyException();
    }

    @Test
    void hasViolations_DetectsViolationsCorrectly() {
        when(denylistRepository.findAll()).thenReturn(List.of(
                ContentDenylist.builder().term("skibidi toilet").category("CHILD_SAFETY").severity("BLOCK").reason("Disturbing theme").build()
        ));

        assertThat(validator.hasViolations("New episode of Skibidi Toilet")).isTrue();
        assertThat(validator.hasViolations("Educational alphabet song for toddlers")).isFalse();
    }
}
