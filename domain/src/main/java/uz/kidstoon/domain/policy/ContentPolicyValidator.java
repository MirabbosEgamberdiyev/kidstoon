package uz.kidstoon.domain.policy;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.ContentDenylist;
import uz.kidstoon.domain.repository.ContentDenylistRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContentPolicyValidator {

    private final ContentDenylistRepository denylistRepository;

    /**
     * Validates that the supplied content does not violate child safety, copyright,
     * trademark, or deceptive metadata policies.
     * Throws KidsToonException(PROMPT_SAFETY_VIOLATION) if any BLOCK severity term is found.
     */
    @Transactional(readOnly = true)
    public void validateContent(String text, String context) {
        if (text == null || text.isBlank()) {
            return;
        }

        List<ContentDenylist> violations = findMatches(text);
        for (ContentDenylist violation : violations) {
            if ("BLOCK".equalsIgnoreCase(violation.getSeverity())) {
                log.warn("Content policy violation in [{}]: matched blocked term '{}' (category: {}, reason: {})",
                        context, violation.getTerm(), violation.getCategory(), violation.getReason());
                throw new KidsToonException(
                        ErrorCode.PROMPT_SAFETY_VIOLATION,
                        String.format("Content contains restricted term '%s' violating policy (%s): %s",
                                violation.getTerm(), violation.getCategory(), violation.getReason())
                );
            } else {
                log.info("Content policy warning in [{}]: matched warning term '{}' (reason: {})",
                        context, violation.getTerm(), violation.getReason());
            }
        }
    }

    /**
     * Checks if the text has any policy violations.
     */
    @Transactional(readOnly = true)
    public boolean hasViolations(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        return findMatches(text).stream()
                .anyMatch(v -> "BLOCK".equalsIgnoreCase(v.getSeverity()));
    }

    /**
     * Returns all matched denylist entries found in the given text.
     */
    @Transactional(readOnly = true)
    public List<ContentDenylist> findMatches(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        String normalized = text.toLowerCase();
        List<ContentDenylist> allEntries = denylistRepository != null ? denylistRepository.findAll() : List.of();
        List<ContentDenylist> matches = new ArrayList<>();

        for (ContentDenylist entry : allEntries) {
            String term = entry.getTerm().toLowerCase().trim();
            if (term.isEmpty()) {
                continue;
            }

            // Word-boundary or substring check
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(term) + "\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            if (pattern.matcher(normalized).find() || normalized.contains(term)) {
                matches.add(entry);
            }
        }

        return matches;
    }
}
