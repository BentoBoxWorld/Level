package world.bentobox.level.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.level.CommonTestSetup;
import world.bentobox.level.config.BlockConfig;

/**
 * Tests for {@link AdminSetValueCommand}
 */
class AdminSetValueCommandTest extends CommonTestSetup {

    @Mock
    private User user;
    @Mock
    private BlockConfig blockConfig;

    private AdminSetValueCommand cmd;

    @Override
    @BeforeEach
    protected void setUp() throws Exception {
        super.setUp();
        when(addon.getBlockConfig()).thenReturn(blockConfig);
        when(blockConfig.isValidKey(anyString())).thenReturn(false);
        when(blockConfig.isValidKey("diamond_block")).thenReturn(true);
        Map<String, Integer> values = new HashMap<>();
        values.put("diamond_block", 100);
        values.put("dirt", 1);
        when(blockConfig.getBlockValues()).thenReturn(values);
        when(addon.setBlockValue(anyString(), anyInt())).thenReturn(true);
        when(user.getTranslation(anyString())).thenAnswer(i -> i.getArgument(0, String.class));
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
    void testNamespacedAndUpperCaseNamesAreAccepted() {
        assertTrue(cmd.canExecute(user, "setvalue", List.of("minecraft:DIAMOND_BLOCK", "500")));
    }

    @Test
    void testSetsTheValue() {
        assertTrue(cmd.canExecute(user, "setvalue", List.of("diamond_block", "500")));
        assertTrue(cmd.execute(user, "setvalue", List.of("diamond_block", "500")));

        verify(addon).setBlockValue("diamond_block", 500);
        verify(user).sendMessage("admin.level.setvalue.changed", "[block]", "diamond_block", TextVariables.NUMBER,
                "100", "[new_number]", "500");
    }

    @Test
    void testNegativeValuesAreAllowed() {
        assertTrue(cmd.canExecute(user, "setvalue", List.of("diamond_block", "-10")));
        assertTrue(cmd.execute(user, "setvalue", List.of("diamond_block", "-10")));
        verify(addon).setBlockValue("diamond_block", -10);
    }

    @Test
    void testSaveFailureIsReported() {
        when(addon.setBlockValue(anyString(), anyInt())).thenReturn(false);

        assertFalse(cmd.execute(user, "setvalue", List.of("diamond_block", "500")));

        verify(user).sendMessage("admin.level.setvalue.not-saved");
        verify(user, never()).sendMessage(eq("admin.level.setvalue.changed"), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString());
    }

    @Test
    void testTabCompleteListsBlocks() {
        List<String> options = cmd.tabComplete(user, "setvalue", List.of("setvalue", "dia")).orElseThrow();
        assertEquals(List.of("diamond_block"), options);
        assertTrue(cmd.tabComplete(user, "setvalue", List.of("setvalue", "dirt", "")).isEmpty());
    }
}
