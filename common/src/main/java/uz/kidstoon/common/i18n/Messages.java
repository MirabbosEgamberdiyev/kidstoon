package uz.kidstoon.common.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * UTF-8 message bundles (i18n/messages_uz|ru|en.properties) shared by all modules.
 * Missing keys fall back to the default language (uz) and finally to the key itself.
 * {@link MessageFormat} is applied only when arguments are supplied, so use typographic quotes
 * (not ASCII apostrophes) in texts that take arguments.
 */
public final class Messages {

    private static final String BASE = "i18n/messages_";
    private static final Map<String, Properties> CACHE = new ConcurrentHashMap<>();

    private Messages() {
    }

    public static String get(String locale, String key, Object... args) {
        String lang = AppLocale.resolve(locale);
        String pattern = bundle(lang).getProperty(key);
        if (pattern == null) {
            pattern = bundle(AppLocale.DEFAULT).getProperty(key);
        }
        if (pattern == null) {
            return key;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(pattern, Locale.forLanguageTag(lang)).format(args);
    }

    public static boolean has(String locale, String key) {
        return bundle(AppLocale.resolve(locale)).containsKey(key);
    }

    public static Set<String> keys(String lang) {
        return bundle(lang).stringPropertyNames();
    }

    private static Properties bundle(String lang) {
        return CACHE.computeIfAbsent(lang, l -> {
            Properties props = new Properties();
            try (InputStream in = Messages.class.getClassLoader().getResourceAsStream(BASE + l + ".properties")) {
                if (in == null) {
                    throw new IllegalStateException("Missing message bundle for language: " + l);
                }
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot load message bundle for language: " + l, e);
            }
            return props;
        });
    }
}
