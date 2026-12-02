package world.bentobox.level.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class TopTenPeriodTest {

    @Test
    void testPeriodIds() {
        LocalDate date = LocalDate.of(2026, 12, 2);
        assertEquals("2026-12-02", TopTenPeriod.DAILY.getPeriodId(date));
        assertEquals("2026-W49", TopTenPeriod.WEEKLY.getPeriodId(date));
        assertEquals("2026-12", TopTenPeriod.MONTHLY.getPeriodId(date));
    }

    @Test
    void testWeekSpansYearEnd() {
        // 1 Jan 2027 is a Friday, so it is still in the last ISO week of 2026
        assertEquals("2026-W53", TopTenPeriod.WEEKLY.getPeriodId(LocalDate.of(2027, 1, 1)));
        assertEquals("2027-W01", TopTenPeriod.WEEKLY.getPeriodId(LocalDate.of(2027, 1, 4)));
    }

    @Test
    void testIdsSortChronologically() {
        assertTrue(TopTenPeriod.MONTHLY.getPeriodId(LocalDate.of(2026, 9, 1))
                .compareTo(TopTenPeriod.MONTHLY.getPeriodId(LocalDate.of(2026, 10, 1))) < 0);
        assertTrue(TopTenPeriod.WEEKLY.getPeriodId(LocalDate.of(2026, 2, 27))
                .compareTo(TopTenPeriod.WEEKLY.getPeriodId(LocalDate.of(2026, 3, 2))) < 0);
    }

    @Test
    void testFromString() {
        assertEquals(TopTenPeriod.MONTHLY, TopTenPeriod.fromString("monthly"));
        assertEquals(TopTenPeriod.MONTHLY, TopTenPeriod.fromString("month"));
        assertEquals(TopTenPeriod.WEEKLY, TopTenPeriod.fromString(" WEEK "));
        assertEquals(TopTenPeriod.DAILY, TopTenPeriod.fromString("day"));
        assertNull(TopTenPeriod.fromString("fortnightly"));
        assertNull(TopTenPeriod.fromString(null));
    }

    @Test
    void testViews() {
        assertEquals(TopTenView.LAST_MONTH, TopTenView.of(TopTenPeriod.MONTHLY, true));
        assertEquals(TopTenView.THIS_WEEK, TopTenView.of(TopTenPeriod.WEEKLY, false));
        assertEquals(TopTenView.YESTERDAY, TopTenView.of(TopTenPeriod.DAILY, true));
        assertEquals(TopTenView.LAST_WEEK, TopTenView.fromString("last-week"));
        assertEquals(TopTenView.ALL_TIME, TopTenView.fromString("all_time"));
        assertNull(TopTenView.fromString("next_month"));
        assertNull(TopTenView.ALL_TIME.getPeriod());
        assertEquals("this-month", TopTenView.THIS_MONTH.getKey());
    }

    @Test
    void testDefaultViewFallsBackWhenUntracked() {
        ConfigSettings settings = new ConfigSettings();
        assertEquals(TopTenView.ALL_TIME, settings.getTopTenDefaultView());
        settings.setTopTenDefaultView(TopTenView.LAST_MONTH);
        assertEquals(TopTenView.LAST_MONTH, settings.getTopTenDefaultView());
        settings.setTopTenDefaultView(TopTenView.YESTERDAY);
        // Daily is not tracked by default
        assertEquals(TopTenView.ALL_TIME, settings.getTopTenDefaultView());
    }
}
