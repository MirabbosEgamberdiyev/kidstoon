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
public class MusicGenerationResult {
    private byte[] audioBytes;
    private byte[] vocalStemBytes;
    private String mimeType;
    private long actualDurationMs;
    private BigDecimal costUsd;
    private String providerTaskId;
}
