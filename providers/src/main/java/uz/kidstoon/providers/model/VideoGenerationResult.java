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
public class VideoGenerationResult {
    private byte[] videoBytes;
    private String mimeType;
    private int width;
    private int height;
    private long durationMs;
    private BigDecimal costUsd;
    private String providerTaskId;
    private boolean isFallbackKenBurns;
}
