package world.bentobox.level.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.level.CommonTestSetup;
import world.bentobox.level.LevelsManager;
import world.bentobox.level.config.ConfigSettings;
import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.config.TopTenView;
import world.bentobox.level.panels.TopLevelPanel;

class IslandTopLastCommandTest extends CommonTestSetup {

    @Mock
    private User user;
    @Mock
    private LevelsManager manager;
    private ConfigSettings settings;
    private IslandTopLastCommand cmd;

    @Override
    @BeforeEach
    protected void setUp() throws Exception {
        super.setUp();
        when(user.getUniqueId()).thenReturn(uuid);
        when(user.isPlayer()).thenReturn(true);
        when(user.getTranslation(anyString())).thenAnswer(i -> i.getArgument(0, String.class));
        settings = new ConfigSettings();
        when(addon.getSettings()).thenReturn(settings);
        when(addon.getManager()).thenReturn(manager);
        when(manager.getTrackedPeriods()).thenAnswer(i -> settings.getTopTenPeriods());
        when(manager.isTracked(any())).thenAnswer(i -> settings.getTopTenPeriods().contains(i.getArgument(0)));
        cmd = new IslandTopLastCommand(addon, ic);
    }

    private void verifyOpened(List<String> args, TopTenView view) {
        try (MockedStatic<TopLevelPanel> panel = mockStatic(TopLevelPanel.class)) {
            assertTrue(cmd.execute(user, "last", args));
            panel.verify(() -> TopLevelPanel.openPanel(any(), any(User.class), any(), any(), eq(view)));
        }
    }

    @Test
    void testSetup() {
        assertEquals("last", cmd.getLabel());
        assertTrue(cmd.isOnlyPlayer());
    }

    @Test
    void testNoArgsShowsLastMonth() {
        verifyOpened(Collections.emptyList(), TopTenView.LAST_MONTH);
    }

    @Test
    void testNoArgsUsesLastDefaultView() {
        settings.setTopTenDefaultView(TopTenView.LAST_WEEK);
        verifyOpened(Collections.emptyList(), TopTenView.LAST_WEEK);
    }

    @Test
    void testNoArgsWeeklyOnly() {
        settings.setTopTenPeriods(List.of(TopTenPeriod.WEEKLY));
        verifyOpened(Collections.emptyList(), TopTenView.LAST_WEEK);
    }

    @Test
    void testWeek() {
        verifyOpened(List.of("week"), TopTenView.LAST_WEEK);
    }

    @Test
    void testUntrackedPeriod() {
        try (MockedStatic<TopLevelPanel> panel = mockStatic(TopLevelPanel.class)) {
            assertFalse(cmd.execute(user, "last", List.of("day")));
            assertFalse(cmd.execute(user, "last", List.of("fortnight")));
            panel.verify(() -> TopLevelPanel.openPanel(any(), any(User.class), any(), any(), any(TopTenView.class)),
                    never());
        }
    }

    @Test
    void testTabComplete() {
        assertEquals(List.of("week", "month"), cmd.tabComplete(user, "last", List.of("")).orElseThrow());
    }
}
