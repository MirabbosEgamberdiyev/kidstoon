package uz.kidstoon.common.enums;

public enum JobStatus {
    PENDING,
    SCRIPT_READY,
    CHARACTERS_READY,
    MUSIC_READY,
    IMAGES_READY,
    CLIPS_READY,
    RENDERED,
    AWAITING_APPROVAL,
    DISTRIBUTING,
    COMPLETED,
    PARTIALLY_COMPLETED,
    FAILED,
    CANCELLED;

    public boolean isTerminal() {
        return this == COMPLETED || this == PARTIALLY_COMPLETED || this == FAILED || this == CANCELLED;
    }
}
