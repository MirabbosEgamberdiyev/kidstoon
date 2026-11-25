package uz.kidstoon.common.enums;

public enum VideoFormat {
    LANDSCAPE_16_9("16:9", 1920, 1080),
    SHORTS_9_16("9:16", 1080, 1920),
    SQUARE_1_1("1:1", 1080, 1080);

    private final String aspectLabel;
    private final int width;
    private final int height;

    VideoFormat(String aspectLabel, int width, int height) {
        this.aspectLabel = aspectLabel;
        this.width = width;
        this.height = height;
    }

    public String getAspectLabel() {
        return aspectLabel;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
