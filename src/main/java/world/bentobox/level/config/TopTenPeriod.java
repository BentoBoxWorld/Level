package world.bentobox.level.config;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.Locale;

import org.eclipse.jdt.annotation.Nullable;

/**
 * The length of a periodic top ten. Each period has an identifier that changes
 * when a new period starts. Identifiers of the same period type sort
 * chronologically as strings.
 *
 * @author tastybento
 */
public enum TopTenPeriod {
    /**
     * A new period starts at midnight every day, e.g. {@code 2026-12-02}
     */
    DAILY,
    /**
     * A new period starts every Monday (ISO weeks), e.g. {@code 2026-W49}
     */
    WEEKLY,
    /**
     * A new period starts on the first day of every month, e.g. {@code 2026-12}
     */
    MONTHLY;

    /**
     * Get the identifier of the period that contains this date
     * @param date date
     * @return period identifier
     */
    public String getPeriodId(LocalDate date) {
        return switch (this) {
        case DAILY -> date.toString();
        case WEEKLY -> String.format(Locale.ROOT, "%d-W%02d", date.get(IsoFields.WEEK_BASED_YEAR),
                date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        case MONTHLY -> String.format(Locale.ROOT, "%d-%02d", date.getYear(), date.getMonthValue());
        };
    }

    /**
     * @return lower case name used in placeholders and config, e.g. monthly
     */
    public String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Parse a period. Accepts the period name (monthly) or its unit (month, week, day).
     * @param value text to parse
     * @return period, or null if unknown
     */
    @Nullable
    public static TopTenPeriod fromString(@Nullable String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
        case "DAILY", "DAY" -> DAILY;
        case "WEEKLY", "WEEK" -> WEEKLY;
        case "MONTHLY", "MONTH" -> MONTHLY;
        default -> null;
        };
    }
}
