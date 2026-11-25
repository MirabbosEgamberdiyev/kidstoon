package uz.kidstoon.domain.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PricingEngineTest {

    private PricingEngine pricingEngine;

    @BeforeEach
    void setUp() {
        pricingEngine = new PricingEngine();
    }

    @Test
    @DisplayName("Default 60s single format and language returns base credits (10)")
    void testBaseCreditsCalculation() {
        PricingEngine.CreditQuote quote = pricingEngine.calculateQuote(
                60,
                List.of("YOUTUBE_16_9"),
                List.of("uz"),
                "STANDARD"
        );

        assertThat(quote.baseCredits()).isEqualTo(10L);
        assertThat(quote.totalCredits()).isEqualTo(10L);
        assertThat(quote.formatMultiplier()).isEqualTo(1.0);
        assertThat(quote.languageMultiplier()).isEqualTo(1.0);
        assertThat(quote.qualityMultiplier()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Extended duration scales base credits correctly (+5 per 30s)")
    void testDurationScaling() {
        // 90s = 60s base (10) + 1 block (5) = 15 credits
        long credits90s = pricingEngine.calculateCredits(90, List.of("YOUTUBE_16_9"), List.of("uz"), "STANDARD");
        assertThat(credits90s).isEqualTo(15L);

        // 120s = 60s base (10) + 2 blocks (10) = 20 credits
        long credits120s = pricingEngine.calculateCredits(120, List.of("YOUTUBE_16_9"), List.of("uz"), "STANDARD");
        assertThat(credits120s).isEqualTo(20L);

        // 180s = 60s base (10) + 4 blocks (20) = 30 credits
        long credits180s = pricingEngine.calculateCredits(180, List.of("YOUTUBE_16_9"), List.of("uz"), "STANDARD");
        assertThat(credits180s).isEqualTo(30L);
    }

    @Test
    @DisplayName("Multiple formats apply 1.5x for 2 formats and 2.0x for 3+ formats")
    void testFormatMultipliers() {
        // 2 formats (e.g. 16:9 + 9:16 Shorts) -> 10 * 1.5 = 15 credits
        PricingEngine.CreditQuote quote2 = pricingEngine.calculateQuote(
                60,
                List.of("YOUTUBE_16_9", "SHORTS_9_16"),
                List.of("uz"),
                "STANDARD"
        );
        assertThat(quote2.formatMultiplier()).isEqualTo(1.5);
        assertThat(quote2.totalCredits()).isEqualTo(15L);

        // 3 formats -> 10 * 2.0 = 20 credits
        PricingEngine.CreditQuote quote3 = pricingEngine.calculateQuote(
                60,
                List.of("YOUTUBE_16_9", "SHORTS_9_16", "SQUARE_1_1"),
                List.of("uz"),
                "STANDARD"
        );
        assertThat(quote3.formatMultiplier()).isEqualTo(2.0);
        assertThat(quote3.totalCredits()).isEqualTo(20L);
    }

    @Test
    @DisplayName("Multiple languages apply +0.4 multiplier per extra language")
    void testLanguageMultipliers() {
        // 2 languages (uz, ru) -> 1.0 + 0.4 = 1.4 -> 10 * 1.4 = 14 credits
        PricingEngine.CreditQuote quote = pricingEngine.calculateQuote(
                60,
                List.of("YOUTUBE_16_9"),
                List.of("uz", "ru"),
                "STANDARD"
        );
        assertThat(quote.languageMultiplier()).isEqualTo(1.4);
        assertThat(quote.totalCredits()).isEqualTo(14L);
    }

    @Test
    @DisplayName("High/4K quality mode applies 1.5x multiplier")
    void testQualityMultiplier() {
        PricingEngine.CreditQuote quote = pricingEngine.calculateQuote(
                60,
                List.of("YOUTUBE_16_9"),
                List.of("uz"),
                "HIGH_4K"
        );
        assertThat(quote.qualityMultiplier()).isEqualTo(1.5);
        assertThat(quote.totalCredits()).isEqualTo(15L);
    }

    @Test
    @DisplayName("Combined calculation handles compound multipliers correctly")
    void testCombinedCalculation() {
        // 120s (20 base) * 2 formats (1.5) * 2 languages (1.4) * 4K (1.5)
        // 20 * 1.5 = 30 * 1.4 = 42 * 1.5 = 63 credits
        PricingEngine.CreditQuote quote = pricingEngine.calculateQuote(
                120,
                List.of("YOUTUBE_16_9", "SHORTS_9_16"),
                List.of("uz", "ru"),
                "4K"
        );

        assertThat(quote.baseCredits()).isEqualTo(20L);
        assertThat(quote.totalCredits()).isEqualTo(63L);
    }
}
