package world.bentobox.level.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.bukkit.World;
import org.bukkit.World.Environment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.level.CommonTestSetup;
import world.bentobox.level.Level.SetValueResult;
import world.bentobox.level.config.BlockConfig;

/**
 * Tests for {@link AdminSetValueCommand}
 */
class AdminSetValueCommandTest extends CommonTestSetup {

    @Mock
    private User user;
    @Mock
    private BlockConfig blockConfig;

    private World nether;
    private AdminSetValueCommand cmd;

    @Override
    @BeforeEach
    protected void setUp() throws Exception {
        super.setUp();
        when(addon.getBlockConfig()).thenReturn(blockConfig);
        when(blockConfig.isValidKey(anyString())).thenReturn(false);
        when(blockConfig.isValidKey("diamond_block")).thenReturn(true);
        when(blockConfig.isValidKey("oraxen:RubyBlock")).thenReturn(true);
        when(blockConfig.getBlockNames()).thenReturn(List.of("diamond_block", "dirt", "oraxen:RubyBlock"));
        when(addon.setBlockValue(anyString(), anyInt(), any())).thenReturn(SetValueResult.CHANGED);
        when(addon.getWorldsWithValue(anyString())).thenReturn(List.of());
        when(user.getTranslation(anyString())).thenAnswer(i -> i.getArgument(0, String.class));
        when(user.getTranslation(anyString(), any(String[].class))).thenAnswer(i -> i.getArgument(0, String.class));
        when(world.getName()).thenReturn("bskyblock_world");
        when(world.getEnvironment()).thenReturn(Environment.NORMAL);
        nether = mock(World.class);
        when(nether.getName()).thenReturn("bskyblock_world_nether");
        when(nether.getEnvironment()).thenReturn(Environment.NETHER);
        when(iwm.getNetherWorld(world)).thenReturn(nether);
        when(iwm.getEndWorld(world)).thenReturn(null);
        cmd = new AdminSetValueCommand(addon, ic);
    }

    @Override
    @AfterEach
    protected void tearDown() throws Exception {
        super.tearDown();
    }

    @Test
    void testSetup() {
        assertTrue(cmd.getPermission().contains("admin.level.setvalue"));
        assertFalse(cmd.isOnlyPlayer());
        assertEquals("setvalue", cmd.getLabel());
    }

    @Test
    void testWrongArgCountShowsHelp() {
        assertFalse(cmd.canExecute(user, "setvalue", List.of("diamond_block")));
        verify(user).sendMessage(eq("commands.help.header"), anyString(), anyString());
    }

    @Test
    void testUnknownBlock() {
        assertFalse(cmd.canExecute(user, "setvalue", List.of("not_a_block", "5")));
        verify(user).sendMessage("admin.level.setvalue.unknown-block", "[block]", "not_a_block");
    }

    @Test
    void testInvalidValue() {
        assertFalse(cmd.canExecute(user, "setvalue", List.of("diamond_block", "lots")));
        verify(user).sendMessage("admin.level.setvalue.invalid-value");
    }

    @Test
    void testTrailingDotAndOverflowValuesAreRejected() {
        assertFalse(cmd.canExecute(user, "setvalue", List.of("diamond_block", "5.")));
        assertFalse(cmd.canExecute(user, "setvalue", List.of("diamond_block", "99999999999")));
        verify(user, times(2)).sendMessage("admin.level.setvalue.invalid-value");
    }

    @Test
    void testUnknownWorld() {
        assertFalse(cmd.canExecute(user, "setvalue", List.of("diamond_block", "5", "other_world")));
        verify(user).sendMessage("admin.level.setvalue.unknown-world", TextVariables.NAME, "other_world");
    }

    @Test
    void testGameModeWorldIsAccepted() {
        assertTrue(cmd.canExecute(user, "setvalue", List.of("diamond_block", "5", "bskyblock_world_nether")));
    }

    @Test
    void testKeys() {
        assertEquals("diamond_block", AdminSetValueCommand.key("minecraft:DIAMOND_BLOCK"));
        assertEquals("zombie_spawner", AdminSetValueCommand.key("Zombie_Spawner"));
        // Other namespaces keep their spelling
        assertEquals("oraxen:RubyBlock", AdminSetValueCommand.key("oraxen:RubyBlock"));
        assertTrue(cmd.canExecute(user, "setvalue", List.of("oraxen:RubyBlock", "5")));
    }

    @Test
    void testExecuteAsksFirst() {
        assertTrue(cmd.execute(user, "setvalue", List.of("diamond_block", "500")));
        verify(addon, never()).setBlockValue(anyString(), anyInt(), any());
    }

    @Test
    void testPromptAllWorldsListsRemovedSections() {
        when(addon.getWorldsWithValue("diamond_block")).thenReturn(List.of("bskyblock_world", "acid_world"));
        String prompt = cmd.prompt(user, "diamond_block", 500, null);
        assertTrue(prompt.contains("admin.level.setvalue.confirm-all"));
        assertTrue(prompt.contains("admin.level.setvalue.confirm-removes"));
        assertTrue(prompt.contains("admin.level.setvalue.next-calculation"));
        verify(user).getTranslation("admin.level.setvalue.confirm-removes", "[worlds]", "bskyblock_world, acid_world");
    }

    @Test
    void testPromptAllWorldsNothingToRemove() {
        assertFalse(cmd.prompt(user, "diamond_block", 500, null).contains("confirm-removes"));
    }

    @Test
    void testPromptOneWorld() {
        String overworld = cmd.prompt(user, "diamond_block", 500, world);
        assertTrue(overworld.contains("admin.level.setvalue.confirm-world"));
        assertTrue(overworld.contains("admin.level.setvalue.overworld-note"));
        assertTrue(cmd.prompt(user, "diamond_block", 500, nether).contains("admin.level.setvalue.dimension-note"));
    }

    @Test
    void testSetsTheValue() {
        cmd.setValue(user, "diamond_block", -10, null);
        verify(addon).setBlockValue(eq("diamond_block"), eq(-10), isNull());
        verify(user).sendMessage("admin.level.setvalue.changed", "[block]", "diamond_block", TextVariables.NUMBER, "-10");
    }

    @Test
    void testSetsTheValueInOneWorld() {
        cmd.setValue(user, "diamond_block", 500, nether);
        verify(addon).setBlockValue("diamond_block", 500, "bskyblock_world_nether");
    }

    @Test
    void testSaveFailureIsReported() {
        when(addon.setBlockValue(anyString(), anyInt(), any())).thenReturn(SetValueResult.NOT_SAVED);
        cmd.setValue(user, "diamond_block", 500, null);
        verify(user).sendMessage("admin.level.setvalue.not-saved");
    }

    @Test
    void testReloadFailureIsReported() {
        when(addon.setBlockValue(anyString(), anyInt(), any())).thenReturn(SetValueResult.NOT_RELOADED);
        cmd.setValue(user, "diamond_block", 500, null);
        verify(user).sendMessage("admin.level.setvalue.not-reloaded");
        verify(user, never()).sendMessage(eq("admin.level.setvalue.changed"), any(String[].class));
    }

    @Test
    void testTabComplete() {
        assertEquals(List.of("oraxen:RubyBlock"), cmd.tabComplete(user, "setvalue", List.of("setvalue", "oraxen:R")).orElseThrow());
        assertTrue(cmd.tabComplete(user, "setvalue", List.of("setvalue", "dirt", "")).isEmpty());
        assertEquals(List.of("bskyblock_world", "bskyblock_world_nether"),
                cmd.tabComplete(user, "setvalue", List.of("setvalue", "dirt", "5", "")).orElseThrow());
    }
}
