package world.bentobox.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import world.bentobox.bentobox.Settings;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.AbstractDatabaseHandler;
import world.bentobox.bentobox.database.DatabaseSetup;
import world.bentobox.bentobox.database.DatabaseSetup.DatabaseType;
import world.bentobox.bentobox.managers.RanksManager;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.config.RewardsConfig;
import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.objects.PendingRewards;
import world.bentobox.level.objects.PeriodTopTen;

class PeriodRewardsManagerTest extends CommonTestSetup {

    private AbstractDatabaseHandler<PendingRewards> handler;
    private MockedStatic<DatabaseSetup> mockedDatabaseSetup;
    private PeriodRewardsManager prm;
    private final UUID member = UUID.randomUUID();
    private LevelsManager manager;

    @SuppressWarnings("unchecked")
    @Override
    @BeforeEach
    protected void setUp() throws Exception {
        super.setUp();
        handler = mock(AbstractDatabaseHandler.class);
        mockedDatabaseSetup = Mockito.mockStatic(DatabaseSetup.class);
        DatabaseSetup dbSetup = mock(DatabaseSetup.class);
        mockedDatabaseSetup.when(DatabaseSetup::getDatabase).thenReturn(dbSetup);
        when(dbSetup.getHandler(any())).thenReturn((AbstractDatabaseHandler<Object>) (Object) handler);
        Settings pluginSettings = mock(Settings.class);
        when(plugin.getSettings()).thenReturn(pluginSettings);
        when(pluginSettings.getDatabaseType()).thenReturn(DatabaseType.JSON);

        mockedBukkit.when(Bukkit::isPrimaryThread).thenReturn(true);

        manager = mock(LevelsManager.class);
        when(manager.formatLevel(any())).thenAnswer(i -> String.valueOf((Long) i.getArgument(0)));
        when(addon.getManager()).thenReturn(manager);

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                recipients: MEMBERS
                monthly:
                  '1':
                    - 'say [player] [owner] [rank] [gain] [period] [world]'
                """);
        when(addon.getRewardsConfig()).thenReturn(new RewardsConfig(addon, yaml));
        when(world.getName()).thenReturn("bskyblock-world");
        when(im.getIslandById("island1")).thenReturn(Optional.of(island));
        when(island.getMembers()).thenReturn(Map.of(uuid, RanksManager.OWNER_RANK, member, RanksManager.MEMBER_RANK,
                UUID.randomUUID(), RanksManager.VISITOR_RANK));

        mockedUtil.when(() -> Util.runCommands(any(), anyString(), anyList(), anyString())).thenAnswer(i -> null);

        prm = new PeriodRewardsManager(addon);
    }

    @Override
    @AfterEach
    protected void tearDown() throws Exception {
        mockedDatabaseSetup.closeOnDemand();
        super.tearDown();
    }

    private PeriodTopTen result() {
        return new PeriodTopTen("bskyblock-world", TopTenPeriod.MONTHLY, "2026-11",
                List.of(new PeriodTopTen.Entry("island1", uuid.toString(), "tastybento", 42L),
                        new PeriodTopTen.Entry("island2", UUID.randomUUID().toString(), "second", 10L)));
    }

    @SuppressWarnings("unchecked")
    @Test
    void testOnlineOwnerRunsNowOfflineMemberIsQueued() throws Exception {
        when(p.isOnline()).thenReturn(true);
        prm.giveRewards(world, result());

        // Owner is online: run now with placeholders replaced
        ArgumentCaptor<List<String>> commands = ArgumentCaptor.forClass(List.class);
        mockedUtil.verify(() -> Util.runCommands(eq(User.getInstance(uuid)), eq("tastybento"), commands.capture(),
                anyString()));
        assertEquals(List.of("say [player] [owner] 1 42 2026-11 bskyblock-world"), commands.getValue());

        // Member is offline: queued. Visitors and second place get nothing.
        ArgumentCaptor<PendingRewards> saved = ArgumentCaptor.forClass(PendingRewards.class);
        verify(handler).saveObject(saved.capture());
        assertEquals(member.toString(), saved.getValue().getUniqueId());
        assertEquals(1, saved.getValue().getRewards().size());
        assertEquals("tastybento", saved.getValue().getRewards().get(0).ownerName());
    }

    @Test
    void testNoCommandsForPlace() throws Exception {
        PeriodTopTen weekly = new PeriodTopTen("bskyblock-world", TopTenPeriod.WEEKLY, "2026-W48",
                List.of(new PeriodTopTen.Entry("island1", uuid.toString(), "tastybento", 42L)));
        prm.giveRewards(world, weekly);
        mockedUtil.verify(() -> Util.runCommands(any(), anyString(), anyList(), anyString()), never());
        verify(handler, never()).saveObject(any());
    }

    @Test
    void testRunPendingOnLogin() throws Exception {
        PendingRewards pending = new PendingRewards(uuid.toString());
        pending.getRewards().add(new PendingRewards.Reward("tastybento", List.of("say hi")));
        when(handler.objectExists(uuid.toString())).thenReturn(true);
        when(handler.loadObject(uuid.toString())).thenReturn(pending);

        User user = User.getInstance(p);
        prm.runPending(user);

        mockedUtil.verify(() -> Util.runCommands(user, "tastybento", List.of("say hi"), "Level top ten reward"));
        verify(handler).deleteID(uuid.toString());
    }

    @Test
    void testRunPendingNothingWaiting() throws Exception {
        prm.runPending(User.getInstance(p));
        mockedUtil.verify(() -> Util.runCommands(any(), anyString(), anyList(), anyString()), never());
        verify(handler, never()).deleteID(anyString());
    }
}
