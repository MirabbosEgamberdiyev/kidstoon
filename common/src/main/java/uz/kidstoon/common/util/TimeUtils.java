package uz.kidstoon.common.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public final class TimeUtils {

    public static final ZoneId PACIFIC_ZONE = ZoneId.of("America/Los_Angeles");
    public static final ZoneId TASHKENT_ZONE = ZoneId.of("Asia/Tashkent");

    private TimeUtils() {}

    /**
     * Gets today's date in Pacific Time (America/Los_Angeles), where YouTube quota resets at midnight.
     */
    public static LocalDate getPacificToday() {
        return LocalDate.now(PACIFIC_ZONE);
    }

    /**
     * Converts Instant to Pacific Date.
     */
    public static LocalDate toPacificDate(Instant instant) {
        if (instant == null) {
            return getPacificToday();
        }
        return instant.atZone(PACIFIC_ZONE).toLocalDate();
    }

    /**
     * Next reset Instant at 00:00:00 Pacific Time.
     */
    public static Instant getNextPacificMidnight() {
        ZonedDateTime nowPt = ZonedDateTime.now(PACIFIC_ZONE);
        ZonedDateTime tomorrowMidnightPt = nowPt.toLocalDate().plusDays(1).atStartOfDay(PACIFIC_ZONE);
        return tomorrowMidnightPt.toInstant();
    }

    public static String toIso8601(Instant instant) {
        if (instant == null) {
            return null;
        }
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }
}
