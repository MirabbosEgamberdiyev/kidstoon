package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModerationResult {
    private boolean safe;
    private boolean containsBrandOrCopyright;
    private boolean containsScaryOrViolentContent;
    private String category;
    private List<String> flaggedTerms;
    private String reason;
    private String explanation;
    private boolean repeatOffender;
}
