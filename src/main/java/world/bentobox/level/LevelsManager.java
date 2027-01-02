package world.bentobox.level;

import java.io.IOException;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.AbstractMap;
import java.util.EnumMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

import com.google.common.collect.Maps;

import world.bentobox.bentobox.database.Database;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.level.calculators.EquationEvaluator;
import world.bentobox.level.calculators.Results;
import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.events.IslandLevelCalculatedEvent;
import world.bentobox.level.events.IslandPreLevelEvent;
import world.bentobox.level.events.TopTenPeriodEndedEvent;
import world.bentobox.level.objects.IslandLevels;
import world.bentobox.level.objects.PeriodTopTen;
import world.bentobox.level.objects.TopTenData;
import world.bentobox.level.util.CachedData;

public class LevelsManager {
    private static final String INTOPTEN = "intopten";
    private static final TreeMap<BigInteger, String> LEVELS = new TreeMap<>();
    private static final BigInteger THOUSAND = BigInteger.valueOf(1000);
    private final Level addon;

    // Database handler for level data
    private final Database<IslandLevels> handler;
    // A cache of island levels.
    private final Map<String, IslandLevels> levelsCache;
    // Top ten lists
    private final Map<World, TopTenData> topTenLists;
    // Owners who may not be in the top ten. Island unique id -> owner UUID
    private final Map<String, String> hiddenOwners = new ConcurrentHashMap<>();
    // Cache for top tens
    private Map<World, CachedData> cache = new HashMap<>();

    // ---- Periodic top ten ----
    // Database handler for the final standings of past periods
    private final Database<PeriodTopTen> periodHandler;
    // Levels gained in the current period. Period -> world -> island unique id -> gain
    private final Map<TopTenPeriod, Map<World, Map<String, Long>>> periodGains = new ConcurrentHashMap<>();
    // Final standings of the most recent finished period. Period -> world -> standings
    private final Map<TopTenPeriod, Map<World, PeriodTopTen>> lastPeriods = new ConcurrentHashMap<>();
    // The period id that periodGains holds for each period type
    private final Map<TopTenPeriod, String> trackedPeriods = new EnumMap<>(TopTenPeriod.class);
    // Clock used to work out the current period. Replaceable for testing.
    private Clock clock = Clock.systemDefaultZone();

    public LevelsManager(Level addon) {
        this.addon = addon;
        // Get the BentoBox database
        // Set up the database handler to store and retrieve data
        // Note that these are saved by the BentoBox database
        handler = new Database<>(addon, IslandLevels.class);
        periodHandler = new Database<>(addon, PeriodTopTen.class);
        
        // Initialize the cache
        levelsCache = new HashMap<>();
        // Initialize top ten lists
        topTenLists = new ConcurrentHashMap<>();
        // Units
        LEVELS.put(THOUSAND, addon.getSettings().getKilo());
        LEVELS.put(THOUSAND.pow(2), addon.getSettings().getMega());
        LEVELS.put(THOUSAND.pow(3), addon.getSettings().getGiga());
        LEVELS.put(THOUSAND.pow(4), addon.getSettings().getTera());

    }

    /**
     * Add an island to a top ten
     * 
     * @param island - island to add
     * @param lv     - level
     * @return true if successful, false if not added
     */
    private boolean addToTopTen(Island island, long lv) {
        if (island != null && island.getOwner() != null && island.getWorld() != null && hasTopTenPerm(island)) {
            topTenLists.computeIfAbsent(island.getWorld(), k -> new TopTenData(island.getWorld())).getTopTen()
                    .put(island.getUniqueId(), lv);
            // Invalidate the cache for this world because of the update
            cache.remove(island.getWorld());
            return true;
        }
        return false;
    }

    /**
     * Calculate the island level, set all island member's levels to the result and
     * try to add the owner to the top ten
     * 
     * @param targetPlayer - uuid of targeted player - owner or team member
     * @param island       - island to calculate
     * @return completable future with the results of the calculation
     */
    public CompletableFuture<Results> calculateLevel(UUID targetPlayer, Island island) {
        CompletableFuture<Results> result = new CompletableFuture<>();
        // Fire pre-level calc event
        IslandPreLevelEvent e = new IslandPreLevelEvent(targetPlayer, island);
        Bukkit.getPluginManager().callEvent(e);
        if (e.isCancelled()) {
            return CompletableFuture.completedFuture(null);
        }
        // Add island to the pipeline
        addon.getPipeliner().addIsland(island).thenAccept(r -> {
            // Results are irrelevant because the island is unowned or deleted, or
            // IslandLevelCalcEvent is cancelled
            if (r == null || fireIslandLevelCalcEvent(targetPlayer, island, r)) {
                result.complete(null);
            }
            // Save result
            setIslandResults(island, r);
            // Save the island scan details
            result.complete(r);
        });
        return result;
    }

    /**
     * Fires the IslandLevelCalculatedEvent and returns true if it is canceled
     * 
     * @param targetPlayer - target player
     * @param island       - island
     * @param results      - results set
     * @return true if canceled
     */
    private boolean fireIslandLevelCalcEvent(UUID targetPlayer, Island island, Results results) {
        // Fire post calculation event
        IslandLevelCalculatedEvent ilce = new IslandLevelCalculatedEvent(targetPlayer, island, results);
        Bukkit.getPluginManager().callEvent(ilce);
        if (ilce.isCancelled())
            return true;
        // Set the values if they were altered
        results.setLevel((Long) ilce.getKeyValues().getOrDefault("level", results.getLevel()));
        results.setInitialCount((Long) ilce.getKeyValues().getOrDefault("initialCount", results.getInitialCount()));
        results.setDeathHandicap((int) ilce.getKeyValues().getOrDefault("deathHandicap", results.getDeathHandicap()));
        results.setPointsToNextLevel(
                (Long) ilce.getKeyValues().getOrDefault("pointsToNextLevel", results.getPointsToNextLevel()));
        results.setTotalPoints((Long) ilce.getKeyValues().getOrDefault("totalPoints", results.getTotalPoints()));
        return ((Boolean) ilce.getKeyValues().getOrDefault("isCancelled", false));
    }

    /**
     * Get the string representation of the level. May be converted to shorthand
     * notation, e.g., 104556 = 10.5k
     * 
     * @param lvl - long value to represent
     * @return string of the level.
     */
    public String formatLevel(@Nullable Long lvl) {
        if (lvl == null)
            return "";
        String level = String.valueOf(lvl);
        // Asking for the level of another player
        if (addon.getSettings().isShorthand()) {
            BigInteger levelValue = BigInteger.valueOf(lvl);

            Map.Entry<BigInteger, String> stage = LEVELS.floorEntry(levelValue);

            if (stage != null) { // level > 1000
                // 1 052 -> 1.0k
                // 1 527 314 -> 1.5M
                // 3 874 130 021 -> 3.8G
                // 4 002 317 889 -> 4.0T
                level = new DecimalFormat("#.#").format(
                        levelValue.divide(stage.getKey().divide(THOUSAND)).doubleValue() / 1000.0) + stage.getValue();
            }
        }
        return level;
    }

    /**
     * Get the initial count of the island. Used to zero island levels
     * 
     * @param island - island
     * @return initial count of island
     */
    @SuppressWarnings("deprecation")
    public long getInitialCount(Island island) {
        Long initialLevel = getLevelsData(island).getInitialLevel(); // Backward compatibility check. For all new islands, this should be null.
        Long initialCount = getLevelsData(island).getInitialCount();
        if (initialLevel != null) {
            // Initial level exists so convert it
            if (initialCount == null) { // If initialCount is not null, then this is an edge case and initialCount will be used and initialLevel discarded
                // Convert from level to count
                initialCount = 0L;
                try {
                    initialCount = getNumBlocks(initialLevel, island.getMemberSet().size());
                } catch (Exception e) {
                    addon.logError("Could not convert legacy initial level to count, so it will be set to 0. Error is: "
                            + e.getLocalizedMessage());
                    initialCount = 0L;
                }
            }
            // Null out the old initial level and save
            getLevelsData(island).setInitialLevel(null);
            // Save
            this.setInitialIslandCount(island, initialCount);
        }
        // If initialCount doesn't exist, set it to 0L
        if (initialCount == null) {
            initialCount = 0L;
            getLevelsData(island).setInitialCount(0L);
        }
        return initialCount;
    }

    /**
     * Runs the level calculation using the current formula until the level matches the initial value, or fails.
     * If the formula skips over the level, the first block count above it is used.
     * @param initialLevel - the old initial level
     * @param islandMembers - number of island members
     * @return block count to obtain this level now
     * @throws ParseException if the formula for level calc is bugged
     * @throws IOException if the number of blocks cannot be found for this level
     */
    private long getNumBlocks(final long initialLevel, int islandMembers) throws ParseException, IOException {
        String formula = addon.getSettings().getLevelCalc();
        long levelCost = addon.getSettings().getLevelCost();
        long result = 0;
        long calculatedLevel = EquationEvaluator.evalLevel(formula, result, levelCost, islandMembers);
        long time = System.currentTimeMillis() + 10 * 1000; // 10 seconds
        while (calculatedLevel != initialLevel) {
            if (System.currentTimeMillis() > time) {
                throw new IOException("Timeout: Blocks cannot be found to create this initial level");
            }
            long previousLevel = calculatedLevel;
            result++;
            calculatedLevel = EquationEvaluator.evalLevel(formula, result, levelCost, islandMembers);
            if (previousLevel < initialLevel && calculatedLevel > initialLevel) {
                // Skipped over the level, e.g. 3 * sqrt(blocks) goes from 0 to 3
                break;
            }
        }
        return result;
    }

    /**
     * Get level of island from cache for a player.
     * 
     * @param world        - world where the island is
     * @param targetPlayer - target player UUID
     * @return Level of the player's island or zero if player is unknown or UUID is
     *         null
     */
    public long getIslandLevel(@NonNull World world, @Nullable UUID targetPlayer) {
        return getIslandLevel(world, targetPlayer, false);
    }

    /**
     * Get level of island from cache for a player.
     * 
     * @param world        - world where the island is
     * @param targetPlayer - target player UUID
     * @param ownerOnly    - return level only if the target player is the owner
     * @return Level of the player's island or zero if player is unknown or UUID is
     *         null
     */
    public long getIslandLevel(@NonNull World world, @Nullable UUID targetPlayer, boolean ownerOnly) {
        if (targetPlayer == null)
            return 0L;
        // Get the island
        Island island = addon.getIslands().getIsland(world, targetPlayer);
        if (island == null || island.getOwner() == null || (ownerOnly && !island.getOwner().equals(targetPlayer))) {
            return 0L;
        }
        return getLevelsData(island).getLevel();
    }

    /**
     * Get the maximum level ever given to this island
     * 
     * @param world        - world where the island is
     * @param targetPlayer - target player UUID
     * @return Max level of the player's island or zero if player is unknown or UUID
     *         is null
     */
    public long getIslandMaxLevel(@NonNull World world, @Nullable UUID targetPlayer) {
        if (targetPlayer == null)
            return 0L;
        // Get the island
        Island island = addon.getIslands().getIsland(world, targetPlayer);
        return island == null ? 0L : getLevelsData(island).getMaxLevel();
    }

    /**
     * Returns a formatted string of the target player's island level
     * 
     * @param world        - world where the island is
     * @param targetPlayer - target player's UUID
     * @return Formatted level of player or zero if player is unknown or UUID is
     *         null
     */
    public String getIslandLevelString(@NonNull World world, @Nullable UUID targetPlayer) {
        return formatLevel(getIslandLevel(world, targetPlayer));
    }

    /**
     * Load a level data for the island from the cache or database.
     * 
     * @param island - UUID of island
     * @return IslandLevels object
     */
    @NonNull
    public IslandLevels getLevelsData(@NonNull Island island) {
        String id = island.getUniqueId();
        if (levelsCache.containsKey(id)) {
            return levelsCache.get(id);
        }
        // Get from database if not in cache
        if (handler.objectExists(id)) {
            IslandLevels ld = handler.loadObject(id);
            if (ld != null) {
                levelsCache.put(id, ld);
            } else {
                // Clean up just in case 
                handler.deleteID(id);
                levelsCache.put(id, new IslandLevels(id));
            }
        } else {
            levelsCache.put(id, new IslandLevels(id));
        }
        // Return cached value
        return levelsCache.get(id);
    }

    /**
     * Get the number of points required until the next level since the last level
     * calc
     * 
     * @param world        - world where the island is
     * @param targetPlayer - target player UUID
     * @return string with the number required or blank if the player is unknown
     */
    public String getPointsToNextString(@NonNull World world, @Nullable UUID targetPlayer) {
        if (targetPlayer == null)
            return "";
        Island island = addon.getIslands().getIsland(world, targetPlayer);
        return island == null ? "" : String.valueOf(getLevelsData(island).getPointsToNextLevel());
    }

    /**
     * Get the weighted top ten for this world. Weighting is based on number of
     * players per team.
     * 
     * @param world - world requested
     * @param size  - size of the top ten
     * @return sorted top ten map. The key is the island unique ID
     */
    @NonNull
    public Map<Island, Long> getWeightedTopTen(@NonNull World world, int size) {
        createAndCleanRankings(world);
        Map<Island, Long> weightedTopTen = topTenLists.get(world).getTopTen().entrySet().stream()
                .map(en -> addon.getIslands().getIslandById(en.getKey()).map(island -> {

                    long value = (long) (en.getValue() / (double) Math.max(1, island.getMemberSet().size())); // Calculate
                    // weighted
                    // value
                    return new AbstractMap.SimpleEntry<>(island, value);
                }).orElse(null)) // Handle islands that do not exist according to this ID - old deleted ones
                .filter(Objects::nonNull) // Filter out null entries
                .filter(en -> en.getValue() > 0) // Filter out entries with non-positive values
                .sorted(Collections.reverseOrder(Map.Entry.comparingByValue())) // Sort in descending order of values
                .limit(size) // Limit to the top 'size' entries
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (e1, e2) -> e1, // In case of key
                        // collision, choose
                        // the first one
                        LinkedHashMap::new // Preserves the order of entries
                ));

        // Return the unmodifiable map
        return Collections.unmodifiableMap(weightedTopTen);
    }

    /**
     * Get the top ten for this world. Returns players with the intopten permission.
     * Offline players are returned if they had it when they were last online.
     * 
     * @param world - world requested
     * @param size  - size of the top ten
     * @return sorted top ten map. The key is the island unique ID
     */
    @NonNull
    public Map<String, Long> getTopTen(@NonNull World world, int size) {
        createAndCleanRankings(world);
        CachedData cachedData = cache.get(world);
        Instant now = Instant.now();

        if (cachedData != null && cachedData.getLastUpdated().plusSeconds(1).isAfter(now)) {
            return cachedData.getCachedMap();
        } else {
            Map<String, Long> newTopTen = calculateTopTen(world, size);
            cache.put(world, new CachedData(newTopTen, now));
            return newTopTen;
        }
    }

    private Map<String, Long> calculateTopTen(@NonNull World world, int size) {
        return Collections.unmodifiableMap(topTenLists.get(world).getTopTen().entrySet().stream()
                .filter(l -> l.getValue() > 0).sorted(Collections.reverseOrder(Map.Entry.comparingByValue()))
                .limit(size)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (e1, e2) -> e1, LinkedHashMap::new)));
    }

    void createAndCleanRankings(@NonNull World world) {
        topTenLists.computeIfAbsent(world, TopTenData::new);
        // Remove player from top ten if they do not have the perm
        topTenLists.get(world).getTopTen().keySet().removeIf(u -> addon.getIslands().getIslandById(u)
                .filter(i -> i.getOwner() == null || !hasTopTenPerm(i)).isPresent());
    }

    /**
     * @return the topTenLists
     */
    public Map<World, TopTenData> getTopTenLists() {
        return topTenLists;
    }

    /**
     * Get the rank of the player in the rankings
     * 
     * @param world - world
     * @param uuid  - player UUID
     * @return rank placing - note - placing of 1 means top ranked
     */
    public int getRank(@NonNull World world, UUID uuid) {
        createAndCleanRankings(world);
        Stream<Entry<String, Long>> stream = topTenLists.get(world).getTopTen().entrySet().stream()
                .filter(l -> l.getValue() > 0).sorted(Collections.reverseOrder(Map.Entry.comparingByValue()));
        // Get player's current island
        Island island = addon.getIslands().getIsland(world, uuid);
        String id = island == null ? null : island.getUniqueId();
        return (int) (stream.takeWhile(x -> !x.getKey().equals(id)).map(Map.Entry::getKey).count() + 1);
    }

    /**
     * Checks if the island's owner has the top ten perm. If they are offline, the
     * result from when they were last online is used.
     * 
     * @param island - island with an owner
     * @return true if the owner may be in the top ten
     */
    boolean hasTopTenPerm(@NonNull Island island) {
        Player owner = Bukkit.getPlayer(island.getOwner());
        return owner == null ? !island.getOwner().toString().equals(hiddenOwners.get(island.getUniqueId()))
                : hasTopTenPerm(island.getWorld(), owner);
    }

    private boolean hasTopTenPerm(World world, Player player) {
        return player.hasPermission(addon.getPlugin().getIWM().getPermissionPrefix(world) + INTOPTEN);
    }

    /**
     * Remember if the owner has the top ten perm, because it cannot be checked when
     * they are offline.
     *
     * @param island - island
     * @param owner  - online owner of the island
     */
    public void saveTopTenPerm(@NonNull Island island, @NonNull Player owner) {
        String id = island.getUniqueId();
        String ownerId = owner.getUniqueId().toString();
        boolean hidden = !hasTopTenPerm(island.getWorld(), owner);
        if (hidden == ownerId.equals(hiddenOwners.get(id))) {
            return;
        }
        IslandLevels il = getLevelsData(island);
        il.setHiddenOwner(hidden ? ownerId : null);
        handler.saveObjectAsync(il);
        if (hidden) {
            hiddenOwners.put(id, ownerId);
        } else {
            hiddenOwners.remove(id);
            // Put the island back in the rankings
            addToTopTen(island, il.getLevel());
            updatePeriodGain(island, il);
        }
    }

    /**
     * Loads all the top tens from the database
     */
    public void loadTopTens() {
        topTenLists.clear();
        Bukkit.getScheduler().runTaskAsynchronously(addon.getPlugin(), () -> {
            addon.log("Generating rankings");
            List<IslandLevels> records = handler.loadObjects();
            records.forEach(il -> {
                if (il.getHiddenOwner() != null) {
                    hiddenOwners.put(il.getUniqueId(), il.getHiddenOwner());
                }
                if (il.getLevel() > 0) {
                    // Load islands, but don't cache them
                    addon.getIslands().getIslandById(il.getUniqueId(), false)
                            .ifPresent(i -> this.addToTopTen(i, il.getLevel()));
                }
            });
            topTenLists.keySet().forEach(w -> addon.log("Generated rankings for " + w.getName()));
            loadPeriodRankings(records);
        });
    }

    /**
     * Removes an island from a world's top ten
     * 
     * @param world - world
     * @param uuid  - the island's uuid
     */
    public void removeEntry(World world, String uuid) {
        if (topTenLists.containsKey(world)) {
            topTenLists.get(world).getTopTen().remove(uuid);
            // Invalidate the cache because of this deletion
            cache.remove(world);
        }
        periodGains.values().forEach(m -> {
            Map<String, Long> gains = m.get(world);
            if (gains != null) {
                gains.remove(uuid);
            }
        });
    }

    /**
     * Set an initial island count
     * 
     * @param island - the island to set.
     * @param lv     - initial island count
     */
    public void setInitialIslandCount(@NonNull Island island, long lv) {
        levelsCache.computeIfAbsent(island.getUniqueId(), IslandLevels::new).setInitialCount(lv);
        handler.saveObjectAsync(levelsCache.get(island.getUniqueId()));
    }

    /**
     * Set the island level for the owner of the island that targetPlayer is a
     * member
     * 
     * @param world  - world
     * @param lv     - level
     */
    public void setIslandLevel(@NonNull World world, @NonNull UUID targetPlayer, long lv) {
        // Get the island
        Island island = addon.getIslands().getIsland(world, targetPlayer);
        if (island != null) {
            String id = island.getUniqueId();
            IslandLevels il = levelsCache.computeIfAbsent(id, IslandLevels::new);
            startPeriod(il);
            il.setLevel(lv);
            handler.saveObjectAsync(levelsCache.get(id));
            // Update TopTen
            addToTopTen(island, levelsCache.get(id).getLevel());
            updatePeriodGain(island, il);
        }
    }

    /**
     * Set the island level for the owner of the island that targetPlayer is a
     * member
     * 
     * @param world - world
     * @param owner - owner of the island
     * @param r     - results of the calculation
     */
    private void setIslandResults(Island island, Results r) {
        if (island == null)
            return;
        IslandLevels ld = levelsCache.computeIfAbsent(island.getUniqueId(), IslandLevels::new);
        startPeriod(ld);
        ld.setLevel(r.getLevel());
        ld.setUwCount(Maps.asMap(r.getUwCount().elementSet(), elem -> r.getUwCount().count(elem)));
        ld.setMdCount(Maps.asMap(r.getMdCount().elementSet(), elem -> r.getMdCount().count(elem)));
        ld.setPointsToNextLevel(r.getPointsToNextLevel());
        ld.setTotalPoints(r.getTotalPoints());
        levelsCache.put(island.getUniqueId(), ld);
        handler.saveObjectAsync(ld);
        // Update TopTen
        addToTopTen(island, ld.getLevel());
        updatePeriodGain(island, ld);
    }

    // ---- Periodic top tens ----

    /**
     * Set the clock used to work out the current periods. For testing.
     * @param clock clock
     */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    /**
     * @return the tracked periods, from the config
     */
    public List<TopTenPeriod> getTrackedPeriods() {
        return addon.getSettings().getTrackedTopTenPeriods();
    }

    /**
     * @param period period type
     * @return true if this period is tracked
     */
    public boolean isTracked(@Nullable TopTenPeriod period) {
        return period != null && getTrackedPeriods().contains(period);
    }

    /**
     * Get the id of the current period, e.g. 2026-12 for a monthly period
     * @param period period type
     * @return period id
     */
    @NonNull
    public String getCurrentPeriodId(@NonNull TopTenPeriod period) {
        return period.getPeriodId(LocalDate.now(clock));
    }

    /**
     * Start new periods on this island's data if needed. Must be called before the
     * level is changed so that the level at the start of each period is kept.
     * @param ld island levels data
     */
    private void startPeriod(IslandLevels ld) {
        List<TopTenPeriod> periods = getTrackedPeriods();
        if (!periods.isEmpty()) {
            checkPeriodRollover();
            periods.forEach(p -> ld.startPeriod(p, getCurrentPeriodId(p)));
        }
    }

    /**
     * Update the island's entries in the periodic rankings
     * @param island island
     * @param ld island levels data
     */
    private void updatePeriodGain(Island island, IslandLevels ld) {
        if (island.getWorld() == null) {
            return;
        }
        boolean ranked = island.getOwner() != null && hasTopTenPerm(island);
        for (TopTenPeriod p : getTrackedPeriods()) {
            Map<String, Long> gains = periodGains.computeIfAbsent(p, k -> new ConcurrentHashMap<>())
                    .computeIfAbsent(island.getWorld(), k -> new ConcurrentHashMap<>());
            if (ranked) {
                gains.put(island.getUniqueId(), ld.getPeriodGain(p, getCurrentPeriodId(p)));
            } else {
                gains.remove(island.getUniqueId());
            }
        }
    }

    /**
     * Ends any tracked period that is over. The final standings are saved, logged,
     * announced with {@link TopTenPeriodEndedEvent} and rewarded. Called regularly
     * by a timer and before any level change.
     */
    public synchronized void checkPeriodRollover() {
        for (TopTenPeriod p : getTrackedPeriods()) {
            String current = getCurrentPeriodId(p);
            String tracked = trackedPeriods.get(p);
            if (current.equals(tracked)) {
                continue;
            }
            Map<World, Map<String, Long>> gains = periodGains.computeIfAbsent(p, k -> new ConcurrentHashMap<>());
            if (tracked != null) {
                new HashMap<>(gains).forEach((world, g) -> endPeriod(world, p, tracked, g));
            }
            gains.clear();
            trackedPeriods.put(p, current);
        }
    }

    /**
     * Build the periodic rankings from the database. If the server was offline when
     * a period ended, that period is ended now.
     * @param records all island levels records
     */
    void loadPeriodRankings(List<IslandLevels> records) {
        List<TopTenPeriod> periods = getTrackedPeriods();
        if (periods.isEmpty()) {
            return;
        }
        // Load the final standings of past periods, keeping the latest for each world
        periodHandler.loadObjects().forEach(p -> {
            World world = p.getWorldName() == null ? null : Bukkit.getWorld(p.getWorldName());
            if (world != null && p.getPeriodId() != null && p.getPeriod() != null) {
                lastPeriods.computeIfAbsent(p.getPeriod(), k -> new ConcurrentHashMap<>()).merge(world, p,
                        (a, b) -> a.getPeriodId().compareTo(b.getPeriodId()) >= 0 ? a : b);
            }
        });
        for (TopTenPeriod period : periods) {
            loadPeriodRanking(period, records);
        }
        checkPeriodRollover();
    }

    private void loadPeriodRanking(TopTenPeriod period, List<IslandLevels> records) {
        String current = getCurrentPeriodId(period);
        // The most recent period before this one that has island data
        String previous = records.stream().map(il -> il.getPeriodIds().get(period.name()))
                .filter(id -> id != null && !id.equals(current)).max(String::compareTo).orElse(null);
        Map<World, Map<String, Long>> currentGains = new HashMap<>();
        Map<World, Map<String, Long>> previousGains = new HashMap<>();
        for (IslandLevels il : records) {
            String id = il.getPeriodIds().get(period.name());
            Map<World, Map<String, Long>> target = current.equals(id) ? currentGains
                    : previous != null && previous.equals(id) ? previousGains : null;
            if (target != null) {
                addon.getIslands().getIslandById(il.getUniqueId(), false)
                .filter(i -> i.getWorld() != null && i.getOwner() != null)
                .ifPresent(i -> target.computeIfAbsent(i.getWorld(), k -> new HashMap<>())
                        .put(i.getUniqueId(), il.getPeriodGain(period, id)));
            }
        }
        synchronized (this) {
            // End the previous period if it was not ended while the server was running
            if (previous != null) {
                previousGains.forEach((world, gains) -> {
                    PeriodTopTen last = getLastPeriod(period, world);
                    if (last == null || last.getPeriodId().compareTo(previous) < 0) {
                        endPeriod(world, period, previous, gains);
                    }
                });
            }
            trackedPeriods.putIfAbsent(period, current);
            if (current.equals(trackedPeriods.get(period))) {
                // Gains from calculations made since startup take priority
                Map<World, Map<String, Long>> live = periodGains.computeIfAbsent(period, k -> new ConcurrentHashMap<>());
                currentGains.forEach((world, gains) -> {
                    Map<String, Long> map = live.computeIfAbsent(world, k -> new ConcurrentHashMap<>());
                    gains.forEach(map::putIfAbsent);
                });
            }
        }
    }

    /**
     * Save, log, announce and reward the final standings of a period
     * @param world world
     * @param period period type
     * @param periodId the period that ended
     * @param gains island unique id -> levels gained
     */
    private void endPeriod(World world, TopTenPeriod period, String periodId, Map<String, Long> gains) {
        List<PeriodTopTen.Entry> ranking = rankGains(world, gains, Level.TEN).entrySet().stream().map(en -> {
            UUID owner = addon.getIslands().getIslandById(en.getKey()).map(Island::getOwner).orElse(null);
            return new PeriodTopTen.Entry(en.getKey(), owner == null ? null : owner.toString(),
                    owner == null ? null : addon.getPlayers().getName(owner), en.getValue());
        }).toList();
        PeriodTopTen result = new PeriodTopTen(world.getName(), period, periodId, ranking);
        periodHandler.saveObjectAsync(result);
        lastPeriods.computeIfAbsent(period, k -> new ConcurrentHashMap<>()).put(world, result);
        addon.log("The " + period.getKey() + " top ten for " + periodId + " in " + world.getName() + " has ended.");
        for (int i = 0; i < ranking.size(); i++) {
            PeriodTopTen.Entry e = ranking.get(i);
            addon.log((i + 1) + ". " + Objects.requireNonNullElse(e.ownerName(), "") + " +" + e.gain());
        }
        Bukkit.getPluginManager().callEvent(new TopTenPeriodEndedEvent(world, period, periodId, ranking));
        if (addon.getRewardsManager() != null) {
            addon.getRewardsManager().giveRewards(world, result);
        }
    }

    /**
     * Sort gains, dropping islands that gained nothing, no longer exist, have no
     * owner or whose owner may not be in the top ten
     * @param world world
     * @param gains island unique id -> gain
     * @param size maximum entries
     * @return sorted map, highest gain first
     */
    private Map<String, Long> rankGains(World world, Map<String, Long> gains, int size) {
        return gains.entrySet().stream().filter(en -> en.getValue() > 0)
                .filter(en -> canBeRanked(en.getKey()))
                .sorted(Collections.reverseOrder(Map.Entry.comparingByValue())).limit(size)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (e1, e2) -> e1, LinkedHashMap::new));
    }

    /**
     * @param islandId island unique id
     * @return true if the island exists and has an owner who may be in the top ten
     */
    private boolean canBeRanked(String islandId) {
        return addon.getIslands().getIslandById(islandId)
                .filter(i -> i.getOwner() != null && hasTopTenPerm(i)).isPresent();
    }

    /**
     * Get the top islands by levels gained in the current period
     * @param period period type
     * @param world world
     * @param size maximum entries
     * @return sorted map of island unique id to gain, highest first. Empty if not tracked.
     */
    @NonNull
    public Map<String, Long> getPeriodTopTen(@NonNull TopTenPeriod period, @NonNull World world, int size) {
        if (!isTracked(period)) {
            return Collections.emptyMap();
        }
        checkPeriodRollover();
        return Collections.unmodifiableMap(rankGains(world,
                periodGains.getOrDefault(period, Collections.emptyMap()).getOrDefault(world, Collections.emptyMap()),
                size));
    }

    /**
     * Get the levels gained in the current period by the island of a player
     * @param period period type
     * @param world world
     * @param uuid player UUID
     * @return levels gained, or 0 if unknown or not tracked
     */
    public long getPeriodGain(@NonNull TopTenPeriod period, @NonNull World world, @Nullable UUID uuid) {
        if (uuid == null || !isTracked(period)) {
            return 0L;
        }
        Island island = addon.getIslands().getIsland(world, uuid);
        return island == null ? 0L : getLevelsData(island).getPeriodGain(period, getCurrentPeriodId(period));
    }

    /**
     * Get the rank of a player's island by levels gained in the current period
     * @param period period type
     * @param world world
     * @param uuid player UUID
     * @return rank where 1 is the top, or 0 if the island has not gained any levels
     */
    public int getPeriodRank(@NonNull TopTenPeriod period, @NonNull World world, @Nullable UUID uuid) {
        long gain = getPeriodGain(period, world, uuid);
        if (gain <= 0) {
            return 0;
        }
        checkPeriodRollover();
        return (int) periodGains.getOrDefault(period, Collections.emptyMap())
                .getOrDefault(world, Collections.emptyMap()).entrySet().stream()
                .filter(en -> en.getValue() > gain).filter(en -> canBeRanked(en.getKey())).count() + 1;
    }

    /**
     * Get the final standings of the most recent finished period
     * @param period period type
     * @param world world
     * @return standings, or null if no period has ended yet
     */
    @Nullable
    public PeriodTopTen getLastPeriod(@NonNull TopTenPeriod period, @NonNull World world) {
        Map<World, PeriodTopTen> map = lastPeriods.get(period);
        return map == null ? null : map.get(world);
    }

    /**
     * Removes island from cache when it is deleted
     * 
     * @param uniqueId - id of island
     */
    public void deleteIsland(String uniqueId) {
        levelsCache.remove(uniqueId);
        hiddenOwners.remove(uniqueId);
        handler.deleteID(uniqueId);
    }

    // ---- Block Donation Methods ----

    /**
     * Record a block donation for an island. Items should already be removed from the player's inventory.
     *
     * @param island   the island receiving the donation
     * @param donorUUID UUID of the donating player
     * @param material the material name being donated
     * @param count    how many blocks
     * @param points   the point value of this donation
     */
    public void donateBlocks(@NonNull Island island, @NonNull UUID donorUUID, @NonNull String material, int count, long points) {
        IslandLevels ld = getLevelsData(island);
        ld.addDonation(donorUUID.toString(), material, count, points);
        handler.saveObjectAsync(ld);
    }

    /**
     * Queue a full level recalculation for the island. Call this after donations
     * so that the level/top-ten update immediately.
     *
     * @param island the island to recalculate
     */
    public void recalculateAfterDonation(@NonNull Island island) {
        UUID owner = island.getOwner();
        if (owner != null) {
            calculateLevel(owner, island);
        }
    }

    /**
     * Get the total donated points for an island.
     *
     * @param island the island
     * @return total donated points
     */
    public long getDonatedPoints(@NonNull Island island) {
        return getLevelsData(island).getDonatedPoints();
    }

    /**
     * Get the donated blocks map for an island.
     *
     * @param island the island
     * @return map of material name to count
     */
    public Map<String, Integer> getDonatedBlocks(@NonNull Island island) {
        return getLevelsData(island).getDonatedBlocks();
    }

    // ---- Per-island death tracking ----

    /**
     * Ensure this island's death data has been seeded from the legacy per-world death
     * counts. The seed reproduces what the old calculation would produce right now:
     * the sum of all members' world death counts if {@code sumteamdeaths} is set,
     * otherwise the owner's count. It is stored as anonymous deaths so the island's
     * level does not change when the tracking model changes. Runs at most once per
     * island; new islands are created already migrated with zero deaths.
     *
     * @param island the island to check
     * @return the island's levels data, migrated
     */
    @SuppressWarnings("deprecation") // sumteamdeaths is intentionally read for the legacy seed
    @NonNull
    public IslandLevels checkDeathsMigration(@NonNull Island island) {
        IslandLevels data = getLevelsData(island);
        if (data.isDeathsMigrated()) {
            return data;
        }
        long seed = 0;
        if (island.getWorld() != null) {
            if (addon.getSettings().isSumTeamDeaths()) {
                for (UUID uuid : island.getMemberSet()) {
                    seed += addon.getPlayers().getDeaths(island.getWorld(), uuid);
                }
            } else if (island.getOwner() != null) {
                seed = addon.getPlayers().getDeaths(island.getWorld(), island.getOwner());
            }
        }
        data.setAnonymousDeaths(seed);
        data.setDeathsMigrated(true);
        handler.saveObjectAsync(data);
        return data;
    }

    /**
     * Record a death for a player on this island. The per-player count is capped at
     * the game mode's {@code deaths.max} setting.
     *
     * @param island     the island in whose space the player died
     * @param playerUUID the player who died
     */
    public void addDeath(@NonNull Island island, @NonNull UUID playerUUID) {
        IslandLevels data = checkDeathsMigration(island);
        int max = addon.getPlugin().getIWM().getDeathsMax(island.getWorld());
        if (max <= 0) {
            return;
        }
        data.getMemberDeaths().merge(playerUUID.toString(), 1, (old, one) -> Math.min(max, old + one));
        handler.saveObjectAsync(data);
    }

    /**
     * Fold a departing member's death balance into the island's anonymous death count
     * so that the island's level does not change when they leave.
     *
     * @param island     the island the player is leaving
     * @param playerUUID the departing player
     */
    public void rollDeathsToAnonymous(@NonNull Island island, @NonNull UUID playerUUID) {
        IslandLevels data = checkDeathsMigration(island);
        Integer balance = data.getMemberDeaths().remove(playerUUID.toString());
        if (balance != null && balance > 0) {
            data.setAnonymousDeaths(data.getAnonymousDeaths() + balance);
        }
        handler.saveObjectAsync(data);
    }

    /**
     * Admin set of a player's deaths on this island. The player's count becomes
     * {@code deaths}, capped at the game mode's {@code deaths.max} setting. Anonymous
     * deaths are cleared too: they are unattributed (migrated legacy deaths or deaths
     * of former members), so an admin setting the deaths expects them to go.
     *
     * @param island     the island
     * @param playerUUID the player whose deaths are being set
     * @param deaths     the new death count, zero or more
     */
    public void setDeaths(@NonNull Island island, @NonNull UUID playerUUID, int deaths) {
        IslandLevels data = checkDeathsMigration(island);
        data.setAnonymousDeaths(0);
        int count = capDeaths(island, Math.max(0, deaths));
        if (count > 0) {
            data.getMemberDeaths().put(playerUUID.toString(), count);
        } else {
            data.getMemberDeaths().remove(playerUUID.toString());
        }
        handler.saveObjectAsync(data);
    }

    /**
     * Admin addition of deaths to a player on this island, capped at the game mode's
     * {@code deaths.max} setting.
     *
     * @param island     the island
     * @param playerUUID the player
     * @param amount     the number of deaths to add
     */
    public void addDeaths(@NonNull Island island, @NonNull UUID playerUUID, int amount) {
        if (amount <= 0) {
            return;
        }
        IslandLevels data = checkDeathsMigration(island);
        int current = data.getMemberDeaths().getOrDefault(playerUUID.toString(), 0);
        data.getMemberDeaths().put(playerUUID.toString(), capDeaths(island, (int) Math.min(Integer.MAX_VALUE, (long) current + amount)));
        handler.saveObjectAsync(data);
    }

    /**
     * Admin removal of deaths from a player on this island. Deaths come off the
     * player's own count first and any remainder comes off the island's anonymous
     * deaths. Neither goes below zero.
     *
     * @param island     the island
     * @param playerUUID the player
     * @param amount     the number of deaths to remove
     */
    public void removeDeaths(@NonNull Island island, @NonNull UUID playerUUID, int amount) {
        if (amount <= 0) {
            return;
        }
        IslandLevels data = checkDeathsMigration(island);
        int current = data.getMemberDeaths().getOrDefault(playerUUID.toString(), 0);
        int fromPlayer = Math.min(current, amount);
        if (current - fromPlayer > 0) {
            data.getMemberDeaths().put(playerUUID.toString(), current - fromPlayer);
        } else {
            data.getMemberDeaths().remove(playerUUID.toString());
        }
        data.setAnonymousDeaths(Math.max(0, data.getAnonymousDeaths() - (amount - fromPlayer)));
        handler.saveObjectAsync(data);
    }

    private int capDeaths(Island island, int deaths) {
        int max = addon.getPlugin().getIWM().getDeathsMax(island.getWorld());
        return max > 0 ? Math.min(max, deaths) : deaths;
    }

    /**
     * Get the death handicap for an island: anonymous deaths plus all current member
     * deaths in this island's space.
     *
     * @param island the island
     * @return total deaths counting against the island
     */
    public int getDeathHandicap(@NonNull Island island) {
        return (int) Math.min(Integer.MAX_VALUE, checkDeathsMigration(island).getTotalDeaths());
    }

}
