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
public class AiTextGenerationResult {
    private String text;
    private String modelUsed;
    private int promptTokens;
    private int candidateTokens;
    private int totalTokens;
    private long latencyMs;
    private BigDecimal costUsd;
}
