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
public class MusicPromptRequest {
    private String lyrics;
    private String musicStyleEn;
    private int targetDurationSec;
    private int bpm;
    private String key;
}
