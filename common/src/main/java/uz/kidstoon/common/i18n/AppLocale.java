package uz.kidstoon.common.i18n;

import java.util.List;
import java.util.Locale;

/**
 * Resolves the user-facing language (uz, ru or en) from an Accept-Language header or a stored locale tag
 * such as "ru", "ru-RU", "uz_UZ" or "en-US,en;q=0.9". Anything unsupported falls back to {@link #DEFAULT}.
 */
public final class AppLocale {

    public static final String DEFAULT = "uz";
    public static final List<String> SUPPORTED = List.of("uz", "ru", "en");

    private AppLocale() {
    }

    public static String resolve(String headerOrTag) {
        if (headerOrTag == null || headerOrTag.isBlank()) {
            return DEFAULT;
        }
        try {
            List<Locale.LanguageRange> ranges = Locale.LanguageRange.parse(headerOrTag.trim().replace('_', '-'));
            for (Locale.LanguageRange range : ranges) {
                String lang = range.getRange().toLowerCase(Locale.ROOT);
                int dash = lang.indexOf('-');
                if (dash > 0) {
                    lang = lang.substring(0, dash);
                }
                if (SUPPORTED.contains(lang)) {
                    return lang;
                }
            }
        } catch (IllegalArgumentException ignored) {
            // malformed header: fall through to default
        }
        return DEFAULT;
    }
}
