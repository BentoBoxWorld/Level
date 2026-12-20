package world.bentobox.level.calculators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import com.google.common.collect.Multiset;

import world.bentobox.bentobox.managers.HooksManager;
import world.bentobox.level.CommonTestSetup;
import world.bentobox.level.config.BlockConfig;
import world.bentobox.level.config.ConfigSettings;

/**
 * Tests that block limits are applied exactly when counting blocks.
 */
class IslandLevelCalculatorLimitTest extends CommonTestSetup {

    private static final int VALUE = 5;

    @Mock
    private ConfigSettings settings;
    @Mock
    private BlockConfig blockConfig;

    @BeforeEach
    @Override
    protected void setUp() throws Exception {
        super.setUp();
        when(addon.getSettings()).thenReturn(settings);
        when(addon.getBlockConfig()).thenReturn(blockConfig);
        when(blockConfig.getValue(any(), any())).thenReturn(VALUE);
        when(island.getProtectionRange()).thenReturn(16);
        when(island.getWorld()).thenReturn(world);
    }

    private Results count(int blocks) throws Exception {
        IslandLevelCalculator calc = new IslandLevelCalculator(addon, island, new CompletableFuture<>(), false);
        Method checkBlock = IslandLevelCalculator.class.getDeclaredMethod("checkBlock", Material.class, World.class,
                boolean.class);
        checkBlock.setAccessible(true);
        for (int i = 0; i < blocks; i++) {
            checkBlock.invoke(calc, Material.DIAMOND_BLOCK, world, false);
        }
        return calc.getResults();
    }

    @Test
    void limitIsExact() throws Exception {
        assertCounted(10, 9, 9);
        assertCounted(10, 10, 10);
        assertCounted(10, 11, 10);
        assertCounted(10, 15, 10);
        assertCounted(0, 3, 0);
    }

    private void assertCounted(int limit, int blocks, int counted) throws Exception {
        when(blockConfig.getLimit(Material.DIAMOND_BLOCK)).thenReturn(limit);

        Results r = count(blocks);

        assertEquals((long) counted * VALUE, r.rawBlockCount.get(), "points");
        assertEquals(blocks - counted, r.ofCount.count(Material.DIAMOND_BLOCK), "blocks over the limit");
    }

    @Test
    void noLimitCountsEverything() throws Exception {
        when(blockConfig.getLimit(any())).thenReturn(null);

        Results r = count(15);

        assertEquals(15L * VALUE, r.rawBlockCount.get());
        assertEquals(0, r.ofCount.size());
    }

    @Test
    void reportIsCorrectWhenLimitSpansSeaLevel() throws Exception {
        when(blockConfig.getLimit(Material.DIAMOND_BLOCK)).thenReturn(10);
        IslandLevelCalculator calc = new IslandLevelCalculator(addon, island, new CompletableFuture<>(), false);
        Method checkBlock = IslandLevelCalculator.class.getDeclaredMethod("checkBlock", Material.class, World.class,
                boolean.class);
        checkBlock.setAccessible(true);
        for (int i = 0; i < 16; i++) {
            // 8 below sea level, then 8 above of which only 2 are within the limit
            checkBlock.invoke(calc, Material.DIAMOND_BLOCK, world, i < 8);
        }
        Results r = calc.getResults();
        assertEquals(8L * VALUE, r.underWaterBlockCount.get());
        assertEquals(2L * VALUE, r.rawBlockCount.get());

        Method sortedReport = IslandLevelCalculator.class.getDeclaredMethod("sortedReport", int.class, Multiset.class,
                Multiset.class, Map.class);
        sortedReport.setAccessible(true);
        String underwater = sortedReport.invoke(calc, 0, r.uwCount, r.uwWithinLimit, r.uwPoints).toString();
        String regular = sortedReport.invoke(calc, 0, r.mdCount, r.mdWithinLimit, r.mdPoints).toString();
        assertTrue(underwater.contains("8 blocks x 5 = 40"), underwater);
        assertTrue(regular.contains("8 blocks x 5 = 10"), regular);
    }

    /**
     * Processes blocks with UltimateStacker enabled
     * @param blocks number of blocks in the world
     * @param stackAmount stack size UltimateStacker reports for each one
     */
    private Results countWithUltimateStacker(int blocks, int stackAmount) throws Exception {
        HooksManager hooks = mock(HooksManager.class);
        when(plugin.getHooks()).thenReturn(hooks);
        when(hooks.getHook(any())).thenReturn(Optional.empty());
        when(addon.isUltimateStackerEnabled()).thenReturn(true);
        BlockData blockData = mock(BlockData.class);
        when(blockData.getMaterial()).thenReturn(Material.DIAMOND_BLOCK);
        ChunkSnapshot snapshot = mock(ChunkSnapshot.class);
        when(snapshot.getBlockData(anyInt(), anyInt(), anyInt())).thenReturn(blockData);
        IslandLevelCalculator calc = new IslandLevelCalculator(addon, island, new CompletableFuture<>(), false);
        Method processBlock = IslandLevelCalculator.class.getDeclaredMethod("processBlock",
                IslandLevelCalculator.ChunkPair.class, int.class, int.class, int.class, int.class, int.class);
        processBlock.setAccessible(true);
        try (MockedStatic<UltimateStackerCalc> us = mockStatic(UltimateStackerCalc.class)) {
            us.when(() -> UltimateStackerCalc.getStackAmount(any())).thenReturn(stackAmount);
            for (int y = 0; y < blocks; y++) {
                processBlock.invoke(calc, new IslandLevelCalculator.ChunkPair(world, null, snapshot), 0, y, 0, 0, 0);
            }
        }
        return calc.getResults();
    }

    @Test
    void ultimateStackerUnstackedBlocksUseOnePlaceEach() throws Exception {
        when(blockConfig.getLimit(Material.DIAMOND_BLOCK)).thenReturn(10);

        Results r = countWithUltimateStacker(12, 0);

        assertEquals(10L * VALUE, r.rawBlockCount.get());
        assertEquals(2, r.ofCount.size());
    }

    @Test
    void ultimateStackerStacksAreLimited() throws Exception {
        when(blockConfig.getLimit(Material.DIAMOND_BLOCK)).thenReturn(10);

        assertEquals(10L * VALUE, countWithUltimateStacker(1, 500).rawBlockCount.get());
    }

    @Test
    void ultimateStackerUnlimitedStackPointsAreUnchanged() throws Exception {
        when(blockConfig.getLimit(any())).thenReturn(null);

        // The stack amount plus the block itself
        assertEquals(501L * VALUE, countWithUltimateStacker(1, 500).rawBlockCount.get());
    }
}
