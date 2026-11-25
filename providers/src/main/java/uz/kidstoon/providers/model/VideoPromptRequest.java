package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoPromptRequest {
    private byte[] sourceImageBytes;
    private String motionPromptEn;
    private String negativePromptEn;
    private int durationSec;
    private int width;
    private int height;
}
