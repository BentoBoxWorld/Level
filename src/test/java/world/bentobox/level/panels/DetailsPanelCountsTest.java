package world.bentobox.level.panels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.level.CommonTestSetup;
import world.bentobox.level.Level;
import world.bentobox.level.LevelsManager;
import world.bentobox.level.config.BlockConfig;
import world.bentobox.level.objects.IslandLevels;

/**
 * Verifies the counts in the detail panel of blocks found both above and below sea level.
 */
class DetailsPanelCountsTest extends CommonTestSetup {

    @Mock
    private LevelsManager manager;
    @Mock
    private BlockConfig blockConfig;

    private Object panel;

    @BeforeEach
    @Override
    protected void setUp() throws Exception {
        super.setUp();
        IslandLevels levels = new IslandLevels("island");
        levels.setMdCount(new HashMap<>(Map.of(Material.STONE, 10, EntityType.ZOMBIE, 2)));
        levels.setUwCount(new HashMap<>(Map.of(Material.STONE, 3, EntityType.ZOMBIE, 1, Material.SAND, 4)));
        when(addon.getManager()).thenReturn(manager);
        when(addon.getBlockConfig()).thenReturn(blockConfig);
        when(manager.getLevelsData(any())).thenReturn(levels);
        when(blockConfig.getValue(any(), any())).thenReturn(1);
        when(blockConfig.isNotHiddenBlock(any())).thenReturn(true);
        when(im.getIsland(any(World.class), any(User.class))).thenReturn(island);

        var ctor = DetailsPanel.class.getDeclaredConstructor(Level.class, World.class, User.class);
        ctor.setAccessible(true);
        panel = ctor.newInstance(addon, world, User.getInstance(p));
    }

    private Map<Object, Integer> counts(String tab) throws Exception {
        for (Object value : Class.forName(DetailsPanel.class.getName() + "$Tab").getEnumConstants()) {
            if (value.toString().equals(tab)) {
                var active = DetailsPanel.class.getDeclaredField("activeTab");
                active.setAccessible(true);
                active.set(panel, value);
            }
        }
        var update = DetailsPanel.class.getDeclaredMethod("updateFilters");
        update.setAccessible(true);
        update.invoke(panel);
        var field = DetailsPanel.class.getDeclaredField("blockCountList");
        field.setAccessible(true);
        Map<Object, Integer> result = new HashMap<>();
        for (Object block : (List<?>) field.get(panel)) {
            var key = block.getClass().getDeclaredMethod("key");
            var value = block.getClass().getDeclaredMethod("value");
            key.setAccessible(true);
            value.setAccessible(true);
            result.put(key.invoke(block), (Integer) value.invoke(block));
        }
        return result;
    }

    @Test
    void testBlocksAboveAndBelowSeaLevelAreAdded() throws Exception {
        Map<Object, Integer> all = Map.of(Material.STONE, 13, Material.SAND, 4, EntityType.ZOMBIE, 3);
        assertEquals(all, counts("ALL_BLOCKS"));
        assertEquals(all, counts("VALUE_BLOCKS"));
    }

    @Test
    void testEachSideOfSeaLevelByItself() throws Exception {
        assertEquals(10, counts("ABOVE_SEA_LEVEL").get(Material.STONE));
        assertEquals(3, counts("UNDERWATER").get(Material.STONE));
    }

    @Test
    void testSpawnersAboveAndBelowSeaLevelAreAdded() throws Exception {
        assertEquals(Map.of(EntityType.ZOMBIE, 3), counts("SPAWNER"));
    }
}
