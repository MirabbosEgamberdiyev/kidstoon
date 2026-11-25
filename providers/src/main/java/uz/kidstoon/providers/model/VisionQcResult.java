package uz.kidstoon.providers.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VisionQcResult {
    private boolean passed;
    private int score; // 0 to 100
    private boolean charactersPresentAndAccurate;
    private boolean noTextOrWatermark;
    private boolean kidSafe;
    private String feedback;
}
