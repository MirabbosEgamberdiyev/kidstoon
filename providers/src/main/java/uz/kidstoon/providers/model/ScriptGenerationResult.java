package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScriptGenerationResult {
    private String jsonPayload;
    private boolean validated;
    private String schemaVersion;
    private BigDecimal costUsd;
    private int promptTokens;
    private int candidateTokens;
}
