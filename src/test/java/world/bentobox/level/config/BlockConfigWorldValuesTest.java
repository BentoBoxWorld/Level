package world.bentobox.level.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.nio.file.Files;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import world.bentobox.bentobox.util.Util;
import world.bentobox.level.CommonTestSetup;

/**
 * Verifies the order {@link BlockConfig#getValue(World, Object)} uses: the
 * block's own world, then (for nether and end) its overworld, then the
 * baseline value. See issue #217.
 */
class BlockConfigWorldValuesTest extends CommonTestSetup {

    private BlockConfig blockConfig;
    private World nether;
    private World end;

    @BeforeEach
    @Override
    protected void setUp() throws Exception {
        super.setUp();
        nether = mock(World.class);
        end = mock(World.class);
        when(world.getEnvironment()).thenReturn(Environment.NORMAL);
        when(nether.getEnvironment()).thenReturn(Environment.NETHER);
        when(end.getEnvironment()).thenReturn(Environment.THE_END);
        mockedBukkit.when(() -> Bukkit.getWorld("bskyblock_world")).thenReturn(world);
        mockedBukkit.when(() -> Bukkit.getWorld("bskyblock_world_nether")).thenReturn(nether);
        mockedUtil.when(() -> Util.getWorld(nether)).thenReturn(world);
        mockedUtil.when(() -> Util.getWorld(end)).thenReturn(world);

        YamlConfiguration config = new YamlConfiguration();
        config.set("blocks.OAK_LOG", 1);
        config.set("blocks.SAND", 1);
        config.set("blocks.STONE", 1);
        config.set("worlds.bskyblock_world.SAND", 0);
        config.set("worlds.bskyblock_world.OAK_LOG", 2);
        config.set("worlds.bskyblock_world_nether.OAK_LOG", 8);
        File file = Files.createTempFile("blockconfig", ".yml").toFile();
        file.deleteOnExit();
        blockConfig = new BlockConfig(addon, config, file);
    }

    @Test
    @DisplayName("A block in the nether uses the nether's value")
    void netherValue() {
        assertEquals(8, blockConfig.getValue(nether, Material.OAK_LOG));
        assertEquals(2, blockConfig.getValue(world, Material.OAK_LOG));
    }

    @Test
    @DisplayName("Nether and end use the overworld's value when they have none of their own")
    void overworldFallback() {
        assertEquals(0, blockConfig.getValue(nether, Material.SAND));
        assertEquals(0, blockConfig.getValue(end, Material.SAND));
        assertEquals(2, blockConfig.getValue(end, Material.OAK_LOG));
    }

    @Test
    @DisplayName("Blocks with no world value use the baseline value")
    void baselineFallback() {
        assertEquals(1, blockConfig.getValue(nether, Material.STONE));
        assertEquals(1, blockConfig.getValue(end, Material.STONE));
        assertEquals(1, blockConfig.getValue(world, Material.STONE));
    }
}
