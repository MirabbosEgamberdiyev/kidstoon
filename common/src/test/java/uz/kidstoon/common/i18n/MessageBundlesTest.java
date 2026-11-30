package uz.kidstoon.common.i18n;

import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.ErrorCode;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class MessageBundlesTest {

    @Test
    void uzRuEnBundlesHaveIdenticalKeySets() {
        Set<String> uz = new TreeSet<>(Messages.keys("uz"));
        Set<String> ru = new TreeSet<>(Messages.keys("ru"));
        Set<String> en = new TreeSet<>(Messages.keys("en"));

        assertThat(uz).isNotEmpty();
        assertThat(ru).as("ru keys equal uz keys").isEqualTo(uz);
        assertThat(en).as("en keys equal uz keys").isEqualTo(uz);
    }

    @Test
    void placeholdersMatchAcrossLanguagesAndValuesAreNotBlank() {
        Pattern placeholder = Pattern.compile("[{](\\d+)[}]");
        for (String key : Messages.keys("uz")) {
            Set<String> expected = placeholders(placeholder, Messages.get("uz", key));
            for (String lang : AppLocale.SUPPORTED) {
                String value = Messages.get(lang, key);
                assertThat(value).as("%s/%s", lang, key).isNotBlank();
                assertThat(placeholders(placeholder, value)).as("placeholders of %s/%s", lang, key).isEqualTo(expected);
            }
        }
    }

    @Test
    void bundlesAreActuallyTranslated() {
        assertThat(Messages.get("ru", "validation.password.size", 8)).isEqualTo("Пароль должен содержать не менее 8 символов");
        assertThat(Messages.get("en", "validation.password.size", 8)).isEqualTo("Password must be at least 8 characters");
        assertThat(Messages.get("uz", "validation.password.size", 8)).startsWith("Parol kamida 8");
        assertThat(Messages.get("de", "validation.email.required")).isEqualTo(Messages.get("uz", "validation.email.required"));
    }

    @Test
    void appLocaleParsesHeadersAndTags() {
        assertThat(AppLocale.resolve(null)).isEqualTo("uz");
        assertThat(AppLocale.resolve("")).isEqualTo("uz");
        assertThat(AppLocale.resolve("ru")).isEqualTo("ru");
        assertThat(AppLocale.resolve("ru-RU")).isEqualTo("ru");
        assertThat(AppLocale.resolve("ru_RU")).isEqualTo("ru");
        assertThat(AppLocale.resolve("en-US")).isEqualTo("en");
        assertThat(AppLocale.resolve("uz-UZ")).isEqualTo("uz");
        assertThat(AppLocale.resolve("en-US,en;q=0.9,ru;q=0.8")).isEqualTo("en");
        assertThat(AppLocale.resolve("de-DE,ru;q=0.8")).isEqualTo("ru");
        assertThat(AppLocale.resolve("fr")).isEqualTo("uz");
        assertThat(AppLocale.resolve("%%garbage;;")).isEqualTo("uz");
    }

    @Test
    void errorCodeMessagesFollowNormalizedLocale() {
        assertThat(ErrorCode.UNAUTHORIZED.getMessage("ru-RU,ru;q=0.9")).isEqualTo("Требуется авторизация");
        assertThat(ErrorCode.UNAUTHORIZED.getMessage("en-US")).isEqualTo("Authentication required");
        assertThat(ErrorCode.UNAUTHORIZED.getMessage(null)).isEqualTo("Tizimga kirish talab etiladi");
        for (ErrorCode code : ErrorCode.values()) {
            for (String lang : AppLocale.SUPPORTED) {
                assertThat(code.getMessage(lang)).as("%s/%s", code, lang).isNotBlank();
            }
        }
    }

    private static Set<String> placeholders(Pattern p, String text) {
        Set<String> out = new TreeSet<>();
        Matcher m = p.matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }
}
