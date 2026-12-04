package world.bentobox.level.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.File;
import java.util.List;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import world.bentobox.level.Level;
import world.bentobox.level.config.RewardsConfig.Recipients;

class RewardsConfigTest {

    @Test
    void testParseRange() {
        assertArrayEquals(new int[] { 1, 1 }, RewardsConfig.parseRange("1"));
        assertArrayEquals(new int[] { 4, 10 }, RewardsConfig.parseRange("4-10"));
        assertArrayEquals(new int[] { 4, 10 }, RewardsConfig.parseRange(" 4 - 10 "));
        assertNull(RewardsConfig.parseRange("0"));
        assertNull(RewardsConfig.parseRange("10-4"));
        assertNull(RewardsConfig.parseRange("first"));
        assertNull(RewardsConfig.parseRange("1-2-3"));
    }

    @Test
    void testCommands() throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                recipients: owner
                weekly:
                  '1':
                    - first
                  '1-3':
                    - podium
                  bad:
                    - ignored
                """);
        Level addon = mock(Level.class);
        RewardsConfig config = new RewardsConfig(addon, yaml);
        assertEquals(Recipients.OWNER, config.getRecipients());
        assertEquals(List.of("first", "podium"), config.getCommands(TopTenPeriod.WEEKLY, 1));
        assertEquals(List.of("podium"), config.getCommands(TopTenPeriod.WEEKLY, 3));
        assertTrue(config.getCommands(TopTenPeriod.WEEKLY, 4).isEmpty());
        assertTrue(config.getCommands(TopTenPeriod.MONTHLY, 1).isEmpty());
        verify(addon).logWarning(anyString());
    }

    @Test
    void testDefaultFile() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(new File("src/main/resources/rewards.yml"));
        RewardsConfig config = new RewardsConfig(mock(Level.class), yaml);
        assertEquals(Recipients.MEMBERS, config.getRecipients());
        assertEquals(1, config.getCommands(TopTenPeriod.MONTHLY, 1).size());
        assertEquals(1, config.getCommands(TopTenPeriod.MONTHLY, 10).size());
        assertEquals(1, config.getCommands(TopTenPeriod.WEEKLY, 5).size());
        assertTrue(config.getCommands(TopTenPeriod.DAILY, 1).isEmpty());
    }
}
