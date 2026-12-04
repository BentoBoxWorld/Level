package world.bentobox.level.config;

import java.util.Locale;

import org.eclipse.jdt.annotation.Nullable;

/**
 * A view of the top ten: the all-time island levels, the levels gained in the
 * current period, or the final standings of the last period.
 *
 * @author tastybento
 */
public enum TopTenView {
    ALL_TIME(null, false),
    TODAY(TopTenPeriod.DAILY, false),
    YESTERDAY(TopTenPeriod.DAILY, true),
    THIS_WEEK(TopTenPeriod.WEEKLY, false),
    LAST_WEEK(TopTenPeriod.WEEKLY, true),
    THIS_MONTH(TopTenPeriod.MONTHLY, false),
    LAST_MONTH(TopTenPeriod.MONTHLY, true);

    private final TopTenPeriod period;
    private final boolean last;

    TopTenView(TopTenPeriod period, boolean last) {
        this.period = period;
        this.last = last;
    }

    /**
     * @return the period, or null for {@link #ALL_TIME}
     */
    @Nullable
    public TopTenPeriod getPeriod() {
        return period;
    }

    /**
     * @return true if this view shows the final standings of the last period
     */
    public boolean isLast() {
        return last;
    }

    /**
     * @return locale key suffix, e.g. last-month
     */
    public String getKey() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Get the view for a period
     * @param period period
     * @param last true for the last finished period, false for the current one
     * @return view
     */
    public static TopTenView of(TopTenPeriod period, boolean last) {
        for (TopTenView v : values()) {
            if (v.period == period && v.last == last) {
                return v;
            }
        }
        return ALL_TIME;
    }

    /**
     * Parse a view, e.g. LAST_MONTH or last-month
     * @param value text
     * @return view, or null if unknown
     */
    @Nullable
    public static TopTenView fromString(@Nullable String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
