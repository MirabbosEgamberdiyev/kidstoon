package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.VideoFormat;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImagePromptRequest {
    private String promptEn;
    private String negativePromptEn;
    private VideoFormat format;
    private int width;
    private int height;
    private long seed;
    private List<byte[]> referenceImages;
}
