package world.bentobox.level.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import world.bentobox.level.CommonTestSetup;

/**
 * Verifies that blocks listed in hidden-blocks are hidden however they are asked for: the detail
 * panel asks by Material or EntityType, the value panel by key.
 */
class BlockConfigHiddenBlocksTest extends CommonTestSetup {

    private BlockConfig blockConfig;

    @BeforeEach
    @Override
    protected void setUp() throws Exception {
        super.setUp();
        blockConfig = hiding("bedrock", "COBBLESTONE", "oraxen:my_gem");
    }

    private BlockConfig hiding(String... blocks) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.set("hidden-blocks", List.of(blocks));
        File file = Files.createTempFile("blockconfig", ".yml").toFile();
        file.deleteOnExit();
        return new BlockConfig(addon, config, file);
    }

    @Test
    void testHiddenByMaterial() {
        assertTrue(blockConfig.isHiddenBlock(Material.BEDROCK));
        assertTrue(blockConfig.isHiddenBlock(Material.COBBLESTONE));
        assertFalse(blockConfig.isHiddenBlock(Material.STONE));
    }

    @Test
    void testHiddenByKey() {
        assertTrue(blockConfig.isHiddenBlock("bedrock"));
        assertTrue(blockConfig.isHiddenBlock("cobblestone"));
        assertTrue(blockConfig.isHiddenBlock("oraxen:my_gem"));
        assertFalse(blockConfig.isHiddenBlock("stone"));
    }

    @Test
    void testSpawnersHiddenAsOne() throws Exception {
        assertFalse(blockConfig.isHiddenBlock(EntityType.ZOMBIE));
        BlockConfig spawners = hiding("spawner");
        assertTrue(spawners.isHiddenBlock(EntityType.ZOMBIE));
        assertTrue(spawners.isHiddenBlock(Material.SPAWNER));
    }
}
