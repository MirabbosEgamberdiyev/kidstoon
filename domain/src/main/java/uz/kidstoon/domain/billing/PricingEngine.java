package uz.kidstoon.domain.billing;

import org.springframework.stereotype.Component;

import java.util.Collection;

@Component
public class PricingEngine {

    public static final long MIN_CREDITS = 10L;
    public static final int BASE_DURATION_SEC = 60;
    public static final long BASE_CREDITS = 10L;
    public static final long EXTRA_BLOCK_CREDITS = 5L;
    public static final int BLOCK_SIZE_SEC = 30;

    public record CreditQuote(
            long totalCredits,
            long baseCredits,
            double formatMultiplier,
            double languageMultiplier,
            double qualityMultiplier,
            int durationSec,
            int formatCount,
            int languageCount,
            String qualityMode
    ) {}

    /**
     * Calculates the credit cost for a video job based on duration, formats, languages, and quality mode.
     *
     * @param durationSec Video length in seconds
     * @param formats Collection of requested video formats (e.g. YOUTUBE_16_9, SHORTS_9_16)
     * @param languages Collection of audio/subtitle languages (e.g. uz, ru, en)
     * @param qualityMode Render quality mode (e.g. STANDARD, HIGH, 4K)
     * @return CreditQuote containing total credits and calculation breakdown
     */
    public CreditQuote calculateQuote(
            Integer durationSec,
            Collection<String> formats,
            Collection<String> languages,
            String qualityMode
    ) {
        int duration = (durationSec != null && durationSec > 0) ? durationSec : BASE_DURATION_SEC;
        int formatCount = (formats != null && !formats.isEmpty()) ? formats.size() : 1;
        int languageCount = (languages != null && !languages.isEmpty()) ? languages.size() : 1;

        // Base credits formula: 10 credits for <= 60s, +5 credits for each additional 30s block
        long baseCredits = BASE_CREDITS;
        if (duration > BASE_DURATION_SEC) {
            int extraSeconds = duration - BASE_DURATION_SEC;
            int extraBlocks = (int) Math.ceil((double) extraSeconds / BLOCK_SIZE_SEC);
            baseCredits += (extraBlocks * EXTRA_BLOCK_CREDITS);
        }

        // Format multiplier: 1 format = 1.0, 2 formats = 1.5, 3+ formats = 2.0
        double formatMultiplier = 1.0;
        if (formatCount == 2) {
            formatMultiplier = 1.5;
        } else if (formatCount >= 3) {
            formatMultiplier = 2.0;
        }

        // Language multiplier: 1 language = 1.0, +0.4 per additional language
        double languageMultiplier = 1.0 + Math.max(0, languageCount - 1) * 0.4;

        // Quality mode multiplier
        double qualityMultiplier = 1.0;
        if (qualityMode != null) {
            String upperQuality = qualityMode.toUpperCase();
            if (upperQuality.contains("4K") || upperQuality.contains("HIGH") || upperQuality.contains("ULTRA")) {
                qualityMultiplier = 1.5;
            }
        }

        long totalCredits = (long) Math.ceil(baseCredits * formatMultiplier * languageMultiplier * qualityMultiplier);
        totalCredits = Math.max(MIN_CREDITS, totalCredits);

        return new CreditQuote(
                totalCredits,
                baseCredits,
                formatMultiplier,
                languageMultiplier,
                qualityMultiplier,
                duration,
                formatCount,
                languageCount,
                qualityMode != null ? qualityMode : "STANDARD"
        );
    }

    /**
     * Helper to return just the total required credits.
     */
    public long calculateCredits(
            Integer durationSec,
            Collection<String> formats,
            Collection<String> languages,
            String qualityMode
    ) {
        return calculateQuote(durationSec, formats, languages, qualityMode).totalCredits();
    }
}
