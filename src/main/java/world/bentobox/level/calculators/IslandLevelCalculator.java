package world.bentobox.level.calculators;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.plugin.IllegalPluginAccessException;


import com.bgsoftware.wildstacker.api.WildStackerAPI;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.google.common.collect.Multiset;
import com.google.common.collect.Multiset.Entry;
import com.google.common.collect.Multisets;
import com.nexomc.nexo.api.NexoBlocks;
import com.nexomc.nexo.api.NexoFurniture;
import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.mechanics.custom_block.CustomBlockMechanic;

import dev.rosewood.rosestacker.api.RoseStackerAPI;
import us.lynuxcraft.deadsilenceiv.advancedchests.AdvancedChestsAPI;
import us.lynuxcraft.deadsilenceiv.advancedchests.chest.AdvancedChest;
import us.lynuxcraft.deadsilenceiv.advancedchests.chest.gui.page.ChestPage;
import world.bentobox.bentobox.BentoBox;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.hooks.CraftEngineHook;
import world.bentobox.bentobox.hooks.ItemsAdderHook;
import world.bentobox.bentobox.hooks.OraxenHook;
import world.bentobox.bentobox.util.Pair;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.Level;
import world.bentobox.level.calculators.Results.Result;
import world.bentobox.level.config.BlockConfig;
import world.bentobox.level.objects.IslandLevels;
import world.bentobox.level.util.Utils;

public class IslandLevelCalculator {
    private final UUID calcId = UUID.randomUUID();  // ID for hashing
    private static final String LINE_BREAK = "==================================";
    public static final long MAX_AMOUNT = 10000000;
    private static final int CHUNKS_TO_SCAN = 100;
    private final Level addon;
    private final Queue<Pair<Integer, Integer>> chunksToCheck;
    private final Island island;
    private final Map<Object, Integer> limitCount;
    private final CompletableFuture<Results> r;

    private final Results results;
    private long duration;
    private final boolean zeroIsland;
    private final Map<Environment, World> worlds = new EnumMap<>(Environment.class);
    private final int seaHeight;
    private final List<Location> stackedBlocks = new ArrayList<>();
    private final Set<Chunk> chestBlocks = new HashSet<>();
    private final Set<Chunk> furnitureChunks = new HashSet<>();
    private final Map<Location, Boolean> spawners = new HashMap<>();

    /**
     * Constructor to get the level for an island
     * 
     * @param addon      - Level addon
     * @param island     - the island to scan
     * @param r          - completable result that will be completed when the
     *                   calculation is complete
     * @param zeroIsland - true if the calculation is due to an island zeroing
     */
    public IslandLevelCalculator(Level addon, Island island, CompletableFuture<Results> r, boolean zeroIsland) {
        this.addon = addon;
        this.island = island;
        this.r = r;
        this.zeroIsland = zeroIsland;
        results = new Results();
        duration = System.currentTimeMillis();
        chunksToCheck = getChunksToScan(island);
        this.limitCount = new HashMap<>();
        // Get the initial island level
        // TODO: results.initialLevel.set(addon.getInitialIslandLevel(island));
        results.setInitialCount(addon.getInitialIslandCount(island));
        // Set up the worlds
        worlds.put(Environment.NORMAL, Util.getWorld(island.getWorld()));
        // Nether
        if (addon.getSettings().isNether()) {
            World nether = addon.getPlugin().getIWM().getNetherWorld(island.getWorld());
            if (nether != null) {
                worlds.put(Environment.NETHER, nether);
            }
        }
        // End
        if (addon.getSettings().isEnd()) {
            World end = addon.getPlugin().getIWM().getEndWorld(island.getWorld());
            if (end != null) {
                worlds.put(Environment.THE_END, end);
            }
        }
        // Sea Height
        seaHeight = addon.getPlugin().getIWM().getSeaHeight(island.getWorld());
    }

    /**
     * @return true if this island's initial count should be subtracted from its
     *         points: zeroing is on and not switched off for the island's game mode
     */
    private boolean isZeroing() {
        return addon.getSettings().isZeroNewIslandLevels() && !addon.isZeroingDisabled(island.getWorld());
    }

    /**
     * Calculate the level based on the raw points
     * 
     * @param rawPoints - raw points counted on island
     * @return level of island
     */
    private long calculateLevel(final long rawPoints) {
        String calcString = addon.getSettings().getLevelCalc();
        // Reduce count by initial count, if zeroing is done. In donations-only
        // mode the initial count is ignored — it was recorded from a one-off
        // scan of the starter island and would push the level wildly negative
        // when subtracted from donation-only points (e.g. when an admin enables
        // this mode mid-game on islands that already have an initial count).
        long modifiedPoints = rawPoints
                - (isZeroing() && !addon.getSettings().isDonationsOnly()
                        ? results.initialCount.get() : 0);
        // Paste in the values to the formula
        // Use Math.max(1, ...) to prevent division by zero if island_members is used in the formula
        int memberCount = Math.max(1, this.island.getMemberSet().size());
        String withValues = calcString.replace("island_members", String.valueOf(memberCount))
                .replace("blocks", String.valueOf(modifiedPoints))
                .replace("level_cost", String.valueOf(this.addon.getSettings().getLevelCost()));
        // Try and evaluate it
        try {
            return (long) EquationEvaluator.eval(withValues);
        } catch (ParseException e) {
            // Hmm, error.
            addon.getPlugin().logStacktrace(e);
            return 0L;
        }
    }

    /**
     * Adds value to the results based on the namespacedId and whether the block is
     * below sea level or not
     * 
     * @param namespacedId   - namespacedId of the block
     * @param world         - world the block is in
     * @param belowSeaLevel - true if below sea level
     */
    private void checkBlock(String namespacedId, World world, boolean belowSeaLevel) {
        addBlock(namespacedId, world, belowSeaLevel);
    }

    /**
     * Add a block to the results, along with its points if it is within its limit
     * @param obj block identifier - a Material, EntityType or namespaced id
     * @param world         - world the block is in
     * @param belowSeaLevel - true if below sea level
     */
    private void addBlock(Object obj, World world, boolean belowSeaLevel) {
        boolean withinLimit = checkLimit(obj);
        int points = withinLimit ? getValue(obj, world) : 0;
        if (belowSeaLevel) {
            results.underWaterBlockCount.addAndGet(points);
            results.uwCount.add(obj);
            results.uwPoints.merge(obj, (long) points, Long::sum);
        } else {
            results.rawBlockCount.addAndGet(points);
            results.mdCount.add(obj);
            results.mdPoints.merge(obj, (long) points, Long::sum);
        }
        if (withinLimit) {
            (belowSeaLevel ? results.uwWithinLimit : results.mdWithinLimit).add(obj);
        }
    }

    /**
     * Adds value to the results based on the material and whether the block is
     * below sea level or not
     * 
     * @param mat           - material of the block
     * @param world         - world the block is in
     * @param belowSeaLevel - true if below sea level
     */
    private void checkBlock(Material mat, World world, boolean belowSeaLevel) {
        addBlock(mat, world, belowSeaLevel);
    }

    /**
     * Adds value to the results based on the material and whether the block is
     * below sea level or not
     * 
     * @param et            - entity type of the spawner
     * @param world         - world the spawner is in
     * @param belowSeaLevel - true if below sea level
     */
    private void checkSpawner(EntityType et, World world, boolean belowSeaLevel) {
        addBlock(et, world, belowSeaLevel);
    }

    /**
     * Get a set of all the chunks in island
     * 
     * @param island - island
     * @return - set of pairs of x,z coordinates to check
     */
    private Queue<Pair<Integer, Integer>> getChunksToScan(Island island) {
        Queue<Pair<Integer, Integer>> chunkQueue = new ConcurrentLinkedQueue<>();
        for (int x = island.getMinProtectedX(); x < (island.getMinProtectedX() + island.getProtectionRange() * 2
                + 16); x += 16) {
            for (int z = island.getMinProtectedZ(); z < (island.getMinProtectedZ() + island.getProtectionRange() * 2
                    + 16); z += 16) {
                chunkQueue.add(new Pair<>(x >> 4, z >> 4));
            }
        }
        return chunkQueue;
    }

    /**
     * @return the island
     */
    public Island getIsland() {
        return island;
    }

    /**
     * Get the completable result for this calculation
     * 
     * @return the r
     */
    public CompletableFuture<Results> getR() {
        return r;
    }

    /**
     * Get the full analysis report
     * 
     * @return a list of lines
     */
    private List<String> getReport() {
        List<String> reportLines = new ArrayList<>();
        // provide counts
        reportLines.add("Level Log for island in " + addon.getPlugin().getIWM().getFriendlyName(island.getWorld())
                + " at " + Util.xyz(island.getCenter().toVector()));
        reportLines.add("Island owner UUID = " + island.getOwner());
        reportLines.add("Total block value count = " + String.format("%,d", results.rawBlockCount.get()));
        reportLines.add("Formula to calculate island level: " + addon.getSettings().getLevelCalc());
        reportLines.add("Level cost = " + addon.getSettings().getLevelCost());
        reportLines.add("Island members = " + island.getMemberSet().size());
        reportLines.add("Deaths handicap = " + results.deathHandicap.get());
        IslandLevels levelsData = addon.getManager().checkDeathsMigration(island);
        levelsData.getMemberDeaths().forEach((uuid, deaths) -> {
            String name = addon.getPlayers().getName(UUID.fromString(uuid));
            reportLines.add("  Deaths by " + (name.isEmpty() ? uuid : name) + " = " + deaths);
        });
        if (levelsData.getAnonymousDeaths() > 0) {
            reportLines.add("  Deaths by former members or migrated from pre-island tracking = "
                    + levelsData.getAnonymousDeaths());
        }
        /*
        if (isZeroing()) {
            reportLines.add("Initial island level = " + (0L - addon.getManager().getInitialLevel(island)));
        }*/
        if (isZeroing() && !addon.getSettings().isDonationsOnly()) {
            reportLines.add("Initial island count = " + (0L - addon.getManager().getInitialCount(island)));
        }
        reportLines.add("Previous level = " + addon.getManager().getIslandLevel(island.getWorld(), island.getOwner()));
        reportLines.add("New level = " + results.getLevel());
        reportLines.add(LINE_BREAK);
        int total = 0;
        if (!results.uwCount.isEmpty()) {
            reportLines.add("Underwater block count (Multiplier = x" + addon.getSettings().getUnderWaterMultiplier()
                    + ") value");
            reportLines.add("Total number of underwater blocks = " + String.format("%,d", results.uwCount.size()));
            reportLines.addAll(sortedReport(total, results.uwCount, results.uwWithinLimit, results.uwPoints));
        }
        reportLines.add("Regular block count");
        reportLines.add("Total number of blocks = " + String.format("%,d", results.mdCount.size()));
        reportLines.addAll(sortedReport(total, results.mdCount, results.mdWithinLimit, results.mdPoints));

        reportLines.add(
                "Blocks not counted because they exceeded limits: " + String.format("%,d", results.ofCount.size()));
        Iterable<Multiset.Entry<Object>> entriesSortedByCount = results.ofCount.entrySet();
        Iterator<Entry<Object>> it = entriesSortedByCount.iterator();
        while (it.hasNext()) {

            Entry<Object> type = it.next();
            Integer limit = addon.getBlockConfig().getLimit(type.getElement());
            String explain = ")";
            reportLines.add(Util.prettifyText(type.toString()) + ": " + String.format("%,d", type.getCount())
            + " blocks (max " + limit + explain);
        }
        reportLines.add(LINE_BREAK);
        // Donated blocks section
        if (results.donatedPoints.get() > 0) {
            reportLines.add("Donated blocks (permanent contributions):");
            reportLines.add("Total donated points = " + String.format("%,d", results.donatedPoints.get()));
            Map<String, Integer> donatedBlocks = addon.getManager().getDonatedBlocks(island);
            donatedBlocks.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(entry -> {
                    String key = entry.getKey().toLowerCase(java.util.Locale.ENGLISH);
                    Integer value = Objects.requireNonNullElse(addon.getBlockConfig().getValue(island.getWorld(), key), 0);
                    // Cap at the current blockconfig limit so the lines sum to the donated total
                    Integer limit = addon.getBlockConfig().getLimit(key);
                    int counted = limit == null ? entry.getValue() : Math.min(entry.getValue(), limit);
                    long totalValue = (long) value * counted;
                    reportLines.add("  " + Util.prettifyText(entry.getKey()) + " x "
                            + String.format("%,d", entry.getValue())
                            + (counted < entry.getValue() ? " (capped at " + String.format("%,d", counted) + ")" : "")
                            + " = " + String.format("%,d", totalValue) + " points");
                });
            reportLines.add(LINE_BREAK);
        }
        return reportLines;
    }

    /**
     * @return the results
     */
    public Results getResults() {
        return results;
    }

    /**
     * Get value of a material. Values for the block's world trump values for its
     * overworld, which trump regular block values. See BlockConfig#getValue.
     * 
     * @param obj - Material, EntityType, or NamespacedId to check
     * @param world - world the block is in
     * @return value
     */
    private int getValue(Object obj, World world) {
        Integer value = addon.getBlockConfig().getValue(world, obj);
        if (value == null) {
            // Not in config
            results.ncCount.add(obj);
            return 0;
        }
        return value;
    }

    /**
     * Get a chunk async
     * 
     * @param env      - the environment
     * @param pairList - chunk coordinate
     * @return a future chunk or future null if there is no chunk to load, e.g.,
     *         there is no island nether
     */
    private CompletableFuture<List<Chunk>> getWorldChunk(Environment env, Queue<Pair<Integer, Integer>> pairList) {
        if (worlds.containsKey(env)) {
            CompletableFuture<List<Chunk>> r2 = new CompletableFuture<>();
            List<Chunk> chunkList = new ArrayList<>();
            World world = worlds.get(env);
            // Get the chunk, and then coincidentally check the RoseStacker
            loadChunks(r2, world, pairList, chunkList);
            return r2;
        }
        return CompletableFuture.completedFuture(Collections.emptyList());
    }

    /**
     * Load a batch of chunks. All the chunks are requested at once so the server can
     * read them from disk in parallel; requesting them one after another costs about
     * a tick per chunk, which times out on large, fully generated islands.
     */
    private void loadChunks(CompletableFuture<List<Chunk>> r2, World world, Queue<Pair<Integer, Integer>> pairList,
            List<Chunk> chunkList) {
        List<CompletableFuture<Chunk>> futures = new ArrayList<>();
        Pair<Integer, Integer> p;
        while ((p = pairList.poll()) != null) {
            // Never generate chunks. A chunk that has not been generated holds nothing a
            // player has built, and generating a large protected area takes longer than
            // the calculation timeout. The future completes with null for such chunks.
            futures.add(Util.getChunkAtAsync(world, p.x, p.z, false));
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).whenComplete((v, ex) -> {
            if (ex != null) {
                addon.logError("Could not load a chunk for the level scan: " + ex.getMessage());
            }
            // Every future is done at this point, so collecting here needs no locking
            for (CompletableFuture<Chunk> future : futures) {
                Chunk chunk = future.isCompletedExceptionally() ? null : future.getNow(null);
                if (chunk != null) {
                    chunkList.add(chunk);
                    roseStackerCheck(chunk);
                }
            }
            r2.complete(chunkList);
        });
    }

    private void roseStackerCheck(Chunk chunk) {
        if (addon.isRoseStackersEnabled()) {
            RoseStackerAPI.getInstance().getStackedBlocks(Collections.singletonList(chunk)).forEach(e -> {
                // Blocks below sea level can be scored differently
                boolean belowSeaLevel = seaHeight > 0 && e.getLocation().getY() <= seaHeight;
                // Check block once because the base block will be counted in the chunk snapshot
                for (int _x = 0; _x < e.getStackSize() - 1; _x++) {
                    checkBlock(e.getBlock().getType(), chunk.getWorld(), belowSeaLevel);
                }
            });
        }
    }

    /**
     * Checks if another block of this type is within its limit. If it is, it uses up one of the
     * places in the limit. If not, it is recorded as over the limit. This must therefore be called
     * exactly once per block.
     *
     * @param obj A Material, EntityType or namespaced id
     * @return true if the block should be given its value
     */
    private boolean checkLimit(Object obj) {
        Integer limit = addon.getBlockConfig().getLimit(obj);
        if (limit == null) {
            return true;
        }
        int count = limitCount.getOrDefault(obj, 0);
        if (count >= limit) {
            // Add block to ofCount
            this.results.ofCount.add(obj);
            return false;
        }
        limitCount.put(obj, count + 1);
        return true;
    }

    /**
     * Scan all containers in a chunk and count their blocks
     * 
     * @param chunk - the chunk to scan
     */
    private void scanChests(Chunk chunk) {
        // Count blocks in chests
        for (BlockState bs : chunk.getTileEntities()) {
            if (bs instanceof Container container) {
                if (addon.isAdvChestEnabled()) {
                    AdvancedChest<?, ?> aChest = AdvancedChestsAPI.getChestManager().getAdvancedChest(bs.getLocation());
                    if (aChest != null && aChest.getChestType().getName().equals("NORMAL")) {
                        aChest.getPages().stream().map(ChestPage::getItems).forEach(c -> {
                            for (Object i : c) {
                                countItemStack((ItemStack) i, chunk.getWorld());
                            }
                        });
                        continue;
                    }
                }
                // Regular chest
                container.getSnapshotInventory().forEach(i -> countItemStack(i, chunk.getWorld()));
            }
        }
    }

    private void countItemStack(ItemStack i, World world) {
        // Check Oraxen
        if (BentoBox.getInstance().getHooks().getHook("Oraxen").isPresent() && OraxenHook.exists(i)) {
            String id = OraxenHook.getIdByItem(i);
            if (id == null) {
                return;
            }
            id = "oraxen:" + id;
            for (int c = 0; c < i.getAmount(); c++) {
                checkBlock(id, world, false);
            }
            return;
        }
        // Check Nexo
        if (addon.isNexo() && NexoItems.exists(i)) {
            String id = NexoItems.idFromItem(i);
            if (id == null) {
                return;
            }
            id = "nexo:" + id;
            for (int c = 0; c < i.getAmount(); c++) {
                checkBlock(id, world, false);
            }
            return;
        }

        if (i == null || !i.getType().isBlock())
            return;

        for (int c = 0; c < i.getAmount(); c++) {
            if (addon.getSettings().isIncludeShulkersInChest()
                    && i.getItemMeta() instanceof BlockStateMeta blockStateMeta
                    && blockStateMeta.getBlockState() instanceof ShulkerBox shulkerBox) {
                shulkerBox.getSnapshotInventory().forEach(item -> countItemStack(item, world));
            }

            checkBlock(i.getType(), world, false);
        }
    }

    /**
     * Scan the chunk chests and count the blocks. Note that the chunks are a list
     * of all the island chunks in a particular world, so the memory usage is high,
     * but I think most servers can handle it.
     * 
     * @param chunks - a list of chunks to scan
     * @return future that completes when the scan is done and supplies a boolean
     *         that will be true if the scan was successful, false if not
     */
    private CompletableFuture<Boolean> scanChunk(List<Chunk> chunks) {
        // If the chunk hasn't been generated, return
        if (chunks == null || chunks.isEmpty()) {
            return CompletableFuture.completedFuture(false);
        }
        // Count blocks in chunk
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        /*
         * At this point, we need to grab a snapshot of each chunk and then scan it
         * async. At the end, we make the CompletableFuture true to show it is done. I'm
         * not sure how much lag this will cause, but as all the chunks are loaded,
         * maybe not that much.
         */
        List<ChunkPair> preLoad = chunks.stream().map(c -> new ChunkPair(c.getWorld(), c, c.getChunkSnapshot()))
                .toList();
        Bukkit.getScheduler().runTaskAsynchronously(BentoBox.getInstance(), () -> {
            preLoad.forEach(this::scanAsync);
            // Once they are all done, return to the main thread.
            try {
                Bukkit.getScheduler().runTask(addon.getPlugin(), () -> result.complete(true));
            } catch (IllegalPluginAccessException e) {
                // The server is shutting down and the plugin was disabled during the scan, so abandon the
                // calculation. Checking isEnabled() first would still leave a race with the main thread.
                // The result is deliberately not completed because that would continue the scan on this thread.
            }
        });
        return result;
    }

    record ChunkPair(World world, Chunk chunk, ChunkSnapshot chunkSnapshot) {
    }

    private void scanAsync(ChunkPair cp) {
// Track chunks for furniture entity scanning (Oraxen and Nexo are entity-based)
        if (BentoBox.getInstance().getHooks().getHook("Oraxen").isPresent() || addon.isNexo()) {
            furnitureChunks.add(cp.chunk);
        }
        // Get the chunk coordinates and island boundaries once per chunk scan
        int chunkX = cp.chunk.getX() << 4;
        int chunkZ = cp.chunk.getZ() << 4;
        int minX = island.getMinProtectedX();
        int maxX = island.getMaxProtectedX();
        int minZ = island.getMinProtectedZ();
        int maxZ = island.getMaxProtectedZ();

        for (int x = 0; x < 16; x++) {
            int globalX = chunkX + x;
            // Check if the block is within the island's X-boundary
            if (globalX >= minX && globalX < maxX) {
                for (int z = 0; z < 16; z++) {
                    int globalZ = chunkZ + z;
                    // Check if the block is within the island's Z-boundary
                    if (globalZ >= minZ && globalZ < maxZ) {
                        for (int y = cp.world.getMinHeight(); y < cp.world.getMaxHeight(); y++) {
                            processBlock(cp, x, y, z, globalX, globalZ);
                        }
                    }
                }
            }
        }
    }

    /**
     * Processes a single block from a chunk snapshot to calculate its contribution to the island's level.
     * This method is designed to be efficient by minimizing object creation and using direct checks.
     *
     * @param cp      The ChunkPair containing the world, chunk, and snapshot.
     * @param x       The block's X coordinate within the chunk (0-15).
     * @param y       The block's Y coordinate.
     * @param z       The block's Z coordinate within the chunk (0-15).
     * @param globalX The block's global X coordinate in the world.
     * @param globalZ The block's global Z coordinate in the world.
     */
    private void processBlock(ChunkPair cp, int x, int y, int z, int globalX, int globalZ) {
        BlockData blockData = cp.chunkSnapshot.getBlockData(x, y, z);
        Material m = blockData.getMaterial();

        // Determine if the block is below sea level for potential score multipliers.
        boolean belowSeaLevel = seaHeight > 0 && y <= seaHeight;
        // Create a Location object only when needed for more complex checks.
        Location loc = null;

        // === Custom Block Hooks (ItemsAdder, Oraxen, Nexo, CraftEngine) ===
        // These hooks can define custom blocks that override vanilla behavior.
        // They must be checked first.
        if (addon.isItemsAdder() || BentoBox.getInstance().getHooks().getHook("Oraxen").isPresent()
                || addon.isNexo() || addon.isCraftEngine()) {
            loc = new Location(cp.world, globalX, y, globalZ);
            String customBlockId = null;
            if (addon.isItemsAdder()) {
                customBlockId = ItemsAdderHook.getInCustomRegion(loc);
            }
            if (customBlockId == null && BentoBox.getInstance().getHooks().getHook("Oraxen").isPresent()) {
                String oraxenId = OraxenHook.getOraxenBlockID(loc);
                if (oraxenId != null) {
                    customBlockId = "oraxen:" + oraxenId; // Make a namespaced ID
                }
            }
            if (customBlockId == null && addon.isNexo()) {
                CustomBlockMechanic nexoMechanic = NexoBlocks.customBlockMechanic(loc);
                if (nexoMechanic != null) {
                    customBlockId = "nexo:" + nexoMechanic.getItemID();
                }
            }
            if (customBlockId == null && addon.isCraftEngine()) {
                customBlockId = CraftEngineHook.getBlockId(loc);
            }

            if (customBlockId != null) {
                // If a custom block is found, count it and stop further processing for this block.
                checkBlock(customBlockId, cp.world, belowSeaLevel);
                return;
            }
        }

        // === Spawner Handling ===
        // Spawners are a special case. Their type needs to be read from the block state,
        // which requires main thread access. We defer this by adding them to a map to process later.
        if (m == Material.SPAWNER) {
            if (loc == null) loc = new Location(cp.world, globalX, y, globalZ);
            spawners.put(loc, belowSeaLevel);
            // Spawners are also counted as regular blocks, so we continue processing.
        }

        // === Container Block Identification ===
        // If chest counting is enabled, we identify blocks that can hold items.
        // We add the chunk to a set for later scanning, avoiding duplicate chunk processing.
        if (addon.getSettings().isIncludeChests() && m.isInteractable()) {
            switch (m) {
            case CHEST, TRAPPED_CHEST, BARREL, HOPPER, DISPENSER, DROPPER,
            SHULKER_BOX, WHITE_SHULKER_BOX, ORANGE_SHULKER_BOX, MAGENTA_SHULKER_BOX,
            LIGHT_BLUE_SHULKER_BOX, YELLOW_SHULKER_BOX, LIME_SHULKER_BOX, PINK_SHULKER_BOX,
            GRAY_SHULKER_BOX, LIGHT_GRAY_SHULKER_BOX, CYAN_SHULKER_BOX, PURPLE_SHULKER_BOX,
            BLUE_SHULKER_BOX, BROWN_SHULKER_BOX, GREEN_SHULKER_BOX, RED_SHULKER_BOX,
            BLACK_SHULKER_BOX,
            BREWING_STAND, FURNACE, BLAST_FURNACE, SMOKER,
            BEACON, ENCHANTING_TABLE, LECTERN, JUKEBOX:
                chestBlocks.add(cp.chunk);
            break;
            default:
                // Not a container of interest.
                break;
            }
        }

        // === Stacked Block Hooks (WildStacker, RoseStacker, etc.) ===
        // These plugins stack blocks like spawners or cauldrons. We identify potential
        // stacked blocks and add their locations for later, more detailed checks.
        if (addon.isStackersEnabled() && (m == Material.CAULDRON || m == Material.SPAWNER)) {
            if (loc == null) loc = new Location(cp.world, globalX, y, globalZ);
            stackedBlocks.add(loc);
        }
        if (addon.isUltimateStackerEnabled()) {
            if (loc == null) loc = new Location(cp.world, globalX, y, globalZ);
            // Count every block in the stack individually so that limits apply to them
            int stackAmount = UltimateStackerCalc.getStackAmount(loc);
            for (int i = 0; i < stackAmount; i++) {
                checkBlock(m, cp.world, belowSeaLevel);
            }
        }

        // === Slab Handling ===
        // Double slabs are counted as a single, full block. Single slabs are counted
        // as regular blocks. This logic prevents double-counting.
        if (blockData instanceof Slab slab && slab.getType() == Slab.Type.DOUBLE) {
            // This is a full block, so count it and we are done with it.
            checkBlock(m, cp.world, belowSeaLevel);
            return;
        }

        // === Default Block Value Calculation ===
        // If the block is not a special case handled above (like a double slab),
        // count it as a regular block. This includes single slabs.
        checkBlock(m, cp.world, belowSeaLevel);
    }

    /**
     * Scan the next chunk on the island
     * 
     * @return completable boolean future that will be true if more chunks are left
     *         to be scanned, and false if not
     */
    public CompletableFuture<Boolean> scanNextChunk() {
        if (chunksToCheck.isEmpty()) {
            addon.logError("Unexpected: no chunks to scan!");
            // This should not be needed, but just in case
            return CompletableFuture.completedFuture(false);
        }
        // Retrieve and remove from the queue
        Queue<Pair<Integer, Integer>> pairList = new ConcurrentLinkedQueue<>();
        int i = 0;
        while (!chunksToCheck.isEmpty() && i++ < CHUNKS_TO_SCAN) {
            pairList.add(chunksToCheck.poll());
        }
        Queue<Pair<Integer, Integer>> endPairList = new ConcurrentLinkedQueue<>(pairList);
        Queue<Pair<Integer, Integer>> netherPairList = new ConcurrentLinkedQueue<>(pairList);
        // Set up the result
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        // Get chunks and scan
        // Get chunks and scan
        getWorldChunk(Environment.THE_END, endPairList).thenAccept(
                endChunks -> scanChunk(endChunks).thenAccept(b -> getWorldChunk(Environment.NETHER, netherPairList)
                        .thenAccept(netherChunks -> scanChunk(netherChunks)
                                .thenAccept(b2 -> getWorldChunk(Environment.NORMAL, pairList)
                                        .thenAccept(normalChunks -> scanChunk(normalChunks).thenAccept(b3 ->
                                        // Complete the result now that all chunks have been scanned
                                        result.complete(!chunksToCheck.isEmpty())))))));

        return result;
    }

    private Collection<String> sortedReport(int total, Multiset<Object> counts, Multiset<Object> withinLimit,
            Map<Object, Long> points) {
        Collection<String> result = new ArrayList<>();
        Iterable<Multiset.Entry<Object>> entriesSortedByCount = Multisets.copyHighestCountFirst(counts)
                .entrySet();
        for (Entry<Object> en : entriesSortedByCount) {

            int value = 0;
            String name = "";
            if (en.getElement() instanceof Material md) {
                value = Objects.requireNonNullElse(addon.getBlockConfig().getValue(island.getWorld(), md), 0);
                name = Util.prettifyText(md.name());
            } else if (en.getElement() instanceof EntityType et) {
                name = Util.prettifyText(et.name() + BlockConfig.SPAWNER);
                value = Objects.requireNonNullElse(addon.getBlockConfig().getValue(island.getWorld(), et), 0);
            } else if (en.getElement() instanceof String str) {
                name = Util.prettifyText(str);
                value = Objects.requireNonNullElse(addon.getBlockConfig().getValue(island.getWorld(), str), 0);
            }
            // The limit is shared between the sections of the report, so use what was counted in this one
            long expected = (long) value * withinLimit.count(en.getElement());
            long counted = points.getOrDefault(en.getElement(), expected);
            if (counted == expected) {
                result.add(name + ": " + String.format("%,d", en.getCount()) + " blocks x " + value + " = " + counted);
            } else {
                // Some of these blocks are in a world with its own value, e.g. the nether
                result.add(name + ": " + String.format("%,d", en.getCount()) + " blocks = " + counted
                        + " (value varies by world)");
            }
            total += counted;

        }
        result.add("Subtotal = " + total);
        result.add(LINE_BREAK);
        return result;
    }

    /**
     * Finalizes the calculations and makes the report
     */
    public void tidyUp() {
        // Finalize calculations
        results.rawBlockCount
        .addAndGet((long) (results.underWaterBlockCount.get() * addon.getSettings().getUnderWaterMultiplier()));

        // Add donated block points (permanent contributions that persist across recalculations).
        // Recalculate from the donated blocks map using current block config values so the
        // level always reflects the current configuration, even if block values changed since donation.
        // Also apply the current block limit: if the limit was lowered after donation, only count
        // up to the current limit (donated blocks over the limit are silently ignored).
        long donatedPoints = Utils.calculateDonatedPoints(addon.getBlockConfig(), island.getWorld(),
                addon.getManager().getDonatedBlocks(island));
        results.rawBlockCount.addAndGet(donatedPoints);
        results.donatedPoints.set(donatedPoints);

        // Set the death penalty. Deaths are tracked per island: only deaths in this
        // island's space count, and deaths of former members are retained anonymously.
        this.results.deathHandicap.set(this.addon.getManager().getDeathHandicap(island));

        long blockAndDeathPoints = this.results.rawBlockCount.get();
        this.results.totalPoints.set(blockAndDeathPoints);

        if (this.addon.getSettings().getDeathPenalty() > 0) {
            // Proper death penalty calculation.
            blockAndDeathPoints -= this.results.deathHandicap.get() * this.addon.getSettings().getDeathPenalty();
        }
        this.results.level.set(calculateLevel(blockAndDeathPoints));

        // Binary search for points to next level (first point count that exceeds currentLevel)
        long currentLevel = this.results.level.get();
        long lo = blockAndDeathPoints + 1;
        long hi = blockAndDeathPoints + MAX_AMOUNT;
        while (lo < hi) {
            long mid = lo + (hi - lo) / 2;
            if (calculateLevel(mid) > currentLevel) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        this.results.pointsToNextLevel.set(lo - blockAndDeathPoints);

        // Binary search for points accumulated within the current level.
        // Floor at initialCount when zeroing new islands to avoid negative/NaN in non-linear formulas.
        // In donations-only mode, the initial count is ignored (see calculateLevel).
        long minBlocks = isZeroing() && !addon.getSettings().isDonationsOnly()
                ? results.initialCount.get() : 0;
        lo = Math.max(minBlocks, blockAndDeathPoints - MAX_AMOUNT);
        hi = blockAndDeathPoints;
        while (lo < hi) {
            long mid = lo + (hi - lo) / 2;
            if (calculateLevel(mid) >= currentLevel) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        this.results.pointsFromCurrentLevel.set(blockAndDeathPoints - lo);

        // Report
        results.report = getReport();
        // Set the duration
        addon.getPipeliner().setTime(System.currentTimeMillis() - duration);
        // All done.
    }

    /**
     * @return the zeroIsland
     */
    boolean isNotZeroIsland() {
        return !zeroIsland;
    }

    public void scanIsland(Pipeliner pipeliner) {
        // In donations-only mode, skip the chunk scan for regular level calcs:
        // tidyUp() will add the donated points and compute the level from those
        // alone. Zero-island scans (run on island create/reset when
        // zero-new-island-levels is true) still run the full scan so the
        // initial-count handicap is recorded — this lets an admin later
        // disable donations-only without losing the handicap that would
        // otherwise need to be subtracted from the scanned block total.
        if (addon.getSettings().isDonationsOnly() && !zeroIsland) {
            pipeliner.getInProcessQueue().remove(this);
            this.tidyUp();
            this.getR().complete(getResults());
            return;
        }
        // Scan the next chunk
        scanNextChunk().thenAccept(result -> {
            if (!Bukkit.isPrimaryThread()) {
                addon.getPlugin().logError("scanChunk not on Primary Thread!");
            }
            // Timeout check
            if (System.currentTimeMillis()
                    - pipeliner.getInProcessQueue().get(this) > addon.getSettings().getCalculationTimeout() * 60000) {
                // Done
                pipeliner.getInProcessQueue().remove(this);
                getR().complete(new Results(Result.TIMEOUT));
                addon.logError("Level calculation timed out after " + addon.getSettings().getCalculationTimeout()
                        + "m for island: " + getIsland());
                if (!isNotZeroIsland()) {
                    addon.logError("Island level was being zeroed.");
                }
                return;
            }
            if (Boolean.TRUE.equals(result) && !pipeliner.getTask().isCancelled()) {
                // scanNextChunk returns true if there are more chunks to scan
                scanIsland(pipeliner);
            } else {
                // Done
                pipeliner.getInProcessQueue().remove(this);
                BentoBox.getInstance().log("Completed Level scan.");
                // Chunk finished
                // This was the last chunk. Handle stacked blocks, spawners, chests and exit
                handleStackedBlocks().thenCompose(v -> handleSpawners()).thenCompose(v -> handleChests())
                .thenCompose(v -> handleOraxenFurniture())
                .thenCompose(v -> handleNexoFurniture())
                .thenRun(() -> {
                    this.tidyUp();
                    this.getR().complete(getResults());
                });
            }
        });
    }

    private CompletableFuture<Void> handleSpawners() {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Map.Entry<Location, Boolean> en : this.spawners.entrySet()) {
            CompletableFuture<Void> future = Util.getChunkAtAsync(en.getKey()).thenAccept(c -> {
                if (en.getKey().getBlock().getType() == Material.SPAWNER) {
                    EntityType et = ((CreatureSpawner) en.getKey().getBlock().getState()).getSpawnedType();
                    if (et != null) {
                        checkSpawner(et, en.getKey().getWorld(), en.getValue());
                    } else {
                        // This spawner has no spawning capability. Just list it as a spawner block
                        checkBlock(Material.SPAWNER, en.getKey().getWorld(), en.getValue());
                    }
                }
            });
            futures.add(future);
        }
        // Return a CompletableFuture that completes when all futures are done
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));

    }

    private CompletableFuture<Void> handleChests() {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Chunk v : chestBlocks) {
            CompletableFuture<Void> future = Util.getChunkAtAsync(v.getWorld(), v.getX(), v.getZ()).thenAccept(c -> {
                scanChests(c);
            });
            futures.add(future);
        }
        // Return a CompletableFuture that completes when all futures are done
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }

    /**
     * Scans entities in each island chunk for Oraxen furniture and counts them toward the island level.
     * Furniture is entity-based in Oraxen (item displays / armor stands), so it is invisible to the
     * normal block scanner. Only the base entity of each furniture piece is counted to avoid
     * double-counting multi-entity furniture.
     *
     * @return a CompletableFuture that completes when all chunks have been checked
     */
    private CompletableFuture<Void> handleOraxenFurniture() {
        if (!BentoBox.getInstance().getHooks().getHook("Oraxen").isPresent() || furnitureChunks.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        int minX = island.getMinProtectedX();
        int maxX = island.getMaxProtectedX();
        int minZ = island.getMinProtectedZ();
        int maxZ = island.getMaxProtectedZ();
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Chunk chunk : furnitureChunks) {
            CompletableFuture<Void> future = Util.getChunkAtAsync(chunk.getWorld(), chunk.getX(), chunk.getZ())
                    .thenAccept(c -> {
                        for (Entity entity : c.getEntities()) {
                            // Only count the root/base entity of each furniture piece
                            if (!OraxenHook.isBaseEntity(entity)) {
                                continue;
                            }
                            Location loc = entity.getLocation();
                            // Confirm entity is within the island's protected bounds
                            if (loc.getBlockX() < minX || loc.getBlockX() >= maxX
                                    || loc.getBlockZ() < minZ || loc.getBlockZ() >= maxZ) {
                                continue;
                            }
                            var mechanic = OraxenHook.getFurnitureMechanic(entity);
                            if (mechanic == null) {
                                continue;
                            }
                            boolean belowSeaLevel = seaHeight > 0 && loc.getBlockY() <= seaHeight;
                            checkBlock("oraxen:" + mechanic.getItemID(), loc.getWorld(), belowSeaLevel);
                        }
                    });
            futures.add(future);
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }

    /**
     * Scans entities in each island chunk for Nexo furniture and counts them toward the island level.
     * Nexo furniture is entity-based (ItemDisplay entities), so it is invisible to the normal block
     * scanner. Only entities for which a FurnitureMechanic can be resolved are counted, which
     * naturally filters to base furniture entities.
     *
     * @return a CompletableFuture that completes when all chunks have been checked
     */
    private CompletableFuture<Void> handleNexoFurniture() {
        if (!addon.isNexo() || furnitureChunks.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        int minX = island.getMinProtectedX();
        int maxX = island.getMaxProtectedX();
        int minZ = island.getMinProtectedZ();
        int maxZ = island.getMaxProtectedZ();
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Chunk chunk : furnitureChunks) {
            CompletableFuture<Void> future = Util.getChunkAtAsync(chunk.getWorld(), chunk.getX(), chunk.getZ())
                    .thenAccept(c -> {
                        for (Entity entity : c.getEntities()) {
                            Location loc = entity.getLocation();
                            // Confirm entity is within the island's protected bounds
                            if (loc.getBlockX() < minX || loc.getBlockX() >= maxX
                                    || loc.getBlockZ() < minZ || loc.getBlockZ() >= maxZ) {
                                continue;
                            }
                            // getFurnitureMechanic returns non-null only for furniture base entities
                            var mechanic = NexoFurniture.furnitureMechanic(entity);
                            if (mechanic == null) {
                                continue;
                            }
                            boolean belowSeaLevel = seaHeight > 0 && loc.getBlockY() <= seaHeight;
                            checkBlock("nexo:" + mechanic.getItemID(), loc.getWorld(), belowSeaLevel);
                        }
                    });
            futures.add(future);
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }

    private CompletableFuture<Void> handleStackedBlocks() {
        // Deal with any stacked blocks
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Location v : stackedBlocks) {
            CompletableFuture<Void> future = Util.getChunkAtAsync(v).thenAccept(c -> {
                Block stackedBlock = v.getBlock();
                boolean belowSeaLevel = seaHeight > 0 && v.getBlockY() <= seaHeight;
                if (WildStackerAPI.getWildStacker().getSystemManager().isStackedBarrel(stackedBlock)) {
                    StackedBarrel barrel = WildStackerAPI.getStackedBarrel(stackedBlock);
                    int barrelAmt = WildStackerAPI.getBarrelAmount(stackedBlock);
                    for (int _x = 0; _x < barrelAmt; _x++) {
                        checkBlock(barrel.getType(), stackedBlock.getWorld(), belowSeaLevel);
                    }
                } else if (WildStackerAPI.getWildStacker().getSystemManager().isStackedSpawner(stackedBlock)) {
                    int spawnerAmt = WildStackerAPI.getSpawnersAmount((CreatureSpawner) stackedBlock.getState());
                    for (int _x = 0; _x < spawnerAmt; _x++) {
                        checkBlock(stackedBlock.getType(), stackedBlock.getWorld(), belowSeaLevel);
                    }
                }
            });
            futures.add(future);
        }
        // Return a CompletableFuture that completes when all futures are done
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));

    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof IslandLevelCalculator)) return false;
        IslandLevelCalculator that = (IslandLevelCalculator) o;
        return calcId.equals(that.calcId);
    }

    @Override
    public int hashCode() {
        return calcId.hashCode();
    }
}
