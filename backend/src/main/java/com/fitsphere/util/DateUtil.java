package com.fitsphere.util;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Date and time parsing/formatting in the formats of docs/API_CONTRACT.md. */
public final class DateUtil {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private DateUtil() {
    }

    /** Parses YYYY-MM-DD, or returns null when the text is not a valid date. */
    public static LocalDate parseDate(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Parses HH:mm or HH:mm:ss, or returns null when the text is not a valid time. */
    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text.trim()).withNano(0);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Formats a time as HH:mm:ss. */
    public static String formatTime(LocalTime time) {
        return time.format(TIME);
    }

    /**
     * Subscription end date as an inclusive calendar range:
     * {@code startDate.plusMonths(durationMonths).minusDays(1)}.
     * One month from 2026-11-26 ends on 2026-12-25.
     */
    public static LocalDate subscriptionEndDate(LocalDate startDate, int durationMonths) {
        return startDate.plusMonths(durationMonths).minusDays(1);
    }
}
