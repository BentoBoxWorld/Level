package world.bentobox.level;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

import com.nexomc.nexo.api.NexoItems;

import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;

import world.bentobox.bentobox.api.addons.Addon;
import world.bentobox.bentobox.api.addons.GameModeAddon;
import world.bentobox.bentobox.api.configuration.Config;
import world.bentobox.bentobox.api.flags.Flag;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.hooks.CraftEngineHook;
import world.bentobox.bentobox.hooks.ItemsAdderHook;
import world.bentobox.bentobox.hooks.OraxenHook;
import world.bentobox.bentobox.managers.RanksManager;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.calculators.EquationEvaluator;
import world.bentobox.level.calculators.Pipeliner;
import world.bentobox.level.commands.AdminLevelCommand;
import world.bentobox.level.commands.AdminLevelStatusCommand;
import world.bentobox.level.commands.AdminSetInitialLevelCommand;
import world.bentobox.level.commands.AdminSetValueCommand;
import world.bentobox.level.commands.AdminStatsCommand;
import world.bentobox.level.commands.AdminTopCommand;
import world.bentobox.level.commands.IslandDetailCommand;
import world.bentobox.level.commands.IslandDonateCommand;
import world.bentobox.level.commands.IslandLevelCommand;
import world.bentobox.level.commands.IslandTopCommand;
import world.bentobox.level.commands.IslandTopLastCommand;
import world.bentobox.level.commands.IslandValueCommand;
import world.bentobox.level.config.BlockConfig;
import world.bentobox.level.config.ConfigSettings;
import world.bentobox.level.config.RewardsConfig;
import world.bentobox.level.listeners.AdminDeathsListener;
import world.bentobox.level.listeners.IslandActivitiesListeners;
import world.bentobox.level.listeners.JoinLeaveListener;
import world.bentobox.level.listeners.MigrationListener;
import world.bentobox.level.requests.LevelRequestHandler;
import world.bentobox.level.requests.TopTenRequestHandler;
import world.bentobox.visit.VisitAddon;
import world.bentobox.warps.Warp;

/**
 * @author tastybento
 *
 */
public class Level extends Addon {

    // The 10 in top ten
    public static final int TEN = 10;

    /**
     * Flag to control who can donate blocks to raise island level.
     * Default: OWNER only. Can be extended down to MEMBER rank.
     */
    public static final Flag BLOCK_DONATION = new Flag.Builder("ISLAND_BLOCK_DONATION", Material.HOPPER)
            .type(Flag.Type.PROTECTION)
            .defaultRank(RanksManager.OWNER_RANK)
            .minimumRank(RanksManager.MEMBER_RANK)
            .mode(Flag.Mode.BASIC)
            .build();

    // Settings
    private ConfigSettings settings;
    private Config<ConfigSettings> configObject = new Config<>(this, ConfigSettings.class);
    private volatile BlockConfig blockConfig;
    private Pipeliner pipeliner;
    private LevelsManager manager;
    private BukkitTask periodTask;
    private RewardsConfig rewardsConfig = new RewardsConfig();
    private PeriodRewardsManager rewardsManager;
    private boolean stackersEnabled;
    private boolean advChestEnabled;
    private boolean roseStackersEnabled;
    private boolean ultimateStackerEnabled;
    private final List<GameModeAddon> registeredGameModes = new ArrayList<>();

    /**
     * Local variable that stores if warpHook is present.
     */
    private Warp warpHook;

    /**
     * Local variable that stores if visitHook is present.
     */
    private VisitAddon visitHook;

    @Override
    public void onLoad() {
        // Save the default config from config.yml
        saveDefaultConfig();
        if (loadSettings()) {
            // Disable
            logError("Level settings could not load! Addon disabled.");
            setState(State.DISABLED);
        } else {
            configObject.saveConfigObject(settings);
        }

        // Save existing panels.
        this.saveResource("panels/top_panel.yml", false);
        this.saveResource("panels/detail_panel.yml", false);
        this.saveResource("panels/value_panel.yml", false);
        this.saveResource("panels/donation_panel.yml", false);
    }

    private boolean loadSettings() {
        // Load settings again to get worlds
        settings = configObject.loadConfigObject();
        if (settings == null) {
            return true;
        }
        checkLevelFormula();
        return false;
    }

    /**
     * Warn the admin straight away if the level formula cannot be used
     */
    private void checkLevelFormula() {
        try {
            EquationEvaluator.evalLevel(settings.getLevelCalc(), 1, settings.getLevelCost(), 1);
        } catch (ParseException e) {
            logError("level-calc in config.yml is not valid, so all calculated levels will be 0. " + e.getMessage());
        }
    }

    @Override
    public void onEnable() {
        // Everything waits until allLoaded
    }

    @Override
    public void allLoaded() {
        super.allLoaded();
        if (isItemsAdder()) {
            registerItemsAdderDataListener();
        }
        loadBlockSettings();
        loadRewards();
        checkTopPanelTemplate();
        initializePipelineAndManager();
        registerAllListeners();
        registerGameModeCommands();
        registerRequestHandlers();
        hookPlugin("WildStacker", this::hookWildStackers);
        hookAdvancedChests();
        hookPlugin("RoseStacker", this::hookRoseStackers);
        hookPlugin("UltimateStacker", this::hookUltimateStacker);

        // Register the block donation flag
        getPlugin().getFlagsManager().registerFlag(this, BLOCK_DONATION);

        if (this.isEnabled()) {
            hookExtensions();
        }
    }

    private void initializePipelineAndManager() {
        pipeliner = new Pipeliner(this);
        manager = new LevelsManager(this);
        rewardsManager = new PeriodRewardsManager(this);
        if (!getSettings().getTrackedTopTenPeriods().isEmpty()) {
            // Check every minute whether the periodic top ten period has ended
            periodTask = Bukkit.getScheduler().runTaskTimer(getPlugin(), manager::checkPeriodRollover, 1200L, 1200L);
        }
    }

    private void registerAllListeners() {
        registerListener(new IslandActivitiesListeners(this));
        registerListener(new JoinLeaveListener(this));
        registerListener(new MigrationListener(this));
        // The admin deaths event only exists in newer BentoBox versions
        try {
            Class.forName("world.bentobox.bentobox.api.events.player.PlayerDeathsChangedEvent");
            registerListener(new AdminDeathsListener(this));
        } catch (ClassNotFoundException e) {
            log("This BentoBox version does not support syncing admin deaths commands to island levels. Update BentoBox to enable it.");
        }
    }

    private void registerGameModeCommands() {
        registeredGameModes.clear();
        getPlugin().getAddonsManager().getGameModeAddons().stream()
        .filter(gm -> !settings.getGameModes().contains(gm.getDescription().getName())).forEach(gm -> {
            log("Level hooking into " + gm.getDescription().getName());
            registerCommands(gm);
            new PlaceholderManager(this).registerPlaceholders(gm);
            registeredGameModes.add(gm);
        });
    }

    private void registerRequestHandlers() {
        registerRequestHandler(new LevelRequestHandler(this));
        registerRequestHandler(new TopTenRequestHandler(this));
    }

    /**
     * A helper that only executes the provided hookAction if the plugin is not disabled.
     */
    private void hookPlugin(String pluginName, Runnable hookAction) {
        if (!settings.getDisabledPluginHooks().contains(pluginName)) {
            hookAction.run();
        }
    }

    private void hookWildStackers() {
        stackersEnabled = Bukkit.getPluginManager().isPluginEnabled("WildStacker");
        if (stackersEnabled) {
            log("Hooked into WildStackers.");
        }
    }

    private void hookAdvancedChests() {
        if (!settings.getDisabledPluginHooks().contains("AdvancedChests")) {
            Plugin advChest = Bukkit.getPluginManager().getPlugin("AdvancedChests");
            advChestEnabled = advChest != null;
            if (advChestEnabled) {
                if (compareVersions(advChest.getDescription().getVersion(), "23.0") > 0) {
                    log("Hooked into AdvancedChests.");
                } else {
                    logError("Could not hook into AdvancedChests " + advChest.getDescription().getVersion()
                            + " - requires version 23.0 or later");
                    advChestEnabled = false;
                }
            }
        }
    }

    private void hookRoseStackers() {
        roseStackersEnabled = Bukkit.getPluginManager().isPluginEnabled("RoseStacker");
        if (roseStackersEnabled) {
            log("Hooked into RoseStackers.");
        }
    }

    private void hookUltimateStacker() {
        ultimateStackerEnabled = Bukkit.getPluginManager().isPluginEnabled("UltimateStacker");
        if (ultimateStackerEnabled) {
            log("Hooked into UltimateStacker.");
        }
    }

    /**
     * This method tries to hook into addons and plugins
     */
    private void hookExtensions() {
        // Try to find Visit addon and if it does not exist, display a warning
        this.getAddonByName("Visit").ifPresentOrElse(addon -> {
            this.visitHook = (VisitAddon) addon;
            this.log("Level Addon hooked into Visit addon.");
        }, () -> this.visitHook = null);

        // Try to find Warps addon and if it does not exist, display a warning
        this.getAddonByName("Warps").ifPresentOrElse(addon -> {
            this.warpHook = (Warp) addon;
            this.log("Level Addon hooked into Warps addon.");
        }, () -> this.warpHook = null);
    }

    /**
     * Compares versions
     * 
     * @param version1 version 1
     * @param version2 version 2
     * @return {@code <0 if version 1 is older than version 2, =0 if the same, >0 if version 1 is newer than version 2}
     */
    public static int compareVersions(String version1, String version2) {
        int comparisonResult = 0;

        String[] version1Splits = version1.split("\\.");
        String[] version2Splits = version2.split("\\.");
        int maxLengthOfVersionSplits = Math.max(version1Splits.length, version2Splits.length);

        for (int i = 0; i < maxLengthOfVersionSplits; i++) {
            Integer v1 = i < version1Splits.length ? Integer.parseInt(version1Splits[i]) : 0;
            Integer v2 = i < version2Splits.length ? Integer.parseInt(version2Splits[i]) : 0;
            int compare = v1.compareTo(v2);
            if (compare != 0) {
                comparisonResult = compare;
                break;
            }
        }
        return comparisonResult;
    }

    private void registerCommands(GameModeAddon gm) {
        gm.getAdminCommand().ifPresent(adminCommand -> {
            new AdminLevelCommand(this, adminCommand);
            new AdminTopCommand(this, adminCommand);
            new AdminLevelStatusCommand(this, adminCommand);
            if (getSettings().isZeroNewIslandLevels()
                    && !getSettings().getZeroDisabledGameModes().contains(gm.getDescription().getName())) {
                new AdminSetInitialLevelCommand(this, adminCommand);
            }
            new AdminStatsCommand(this, adminCommand);
            new AdminSetValueCommand(this, adminCommand);
        });
        gm.getPlayerCommand().ifPresent(playerCmd -> {
            new IslandLevelCommand(this, playerCmd);
            IslandTopCommand topCommand = new IslandTopCommand(this, playerCmd);
            if (!getSettings().getTrackedTopTenPeriods().isEmpty()) {
                new IslandTopLastCommand(this, topCommand);
            }
            new IslandValueCommand(this, playerCmd);
            // In donations-only mode, there are no scanned blocks to break down,
            // so the detail command is not registered.
            if (!getSettings().isDonationsOnly()) {
                new IslandDetailCommand(this, playerCmd);
            }
            new IslandDonateCommand(this, playerCmd);
        });
    }

    @Override
    public void onDisable() {
        // Stop the pipeline
        if (this.pipeliner != null) {
            pipeliner.stop();
        }
        if (periodTask != null) {
            periodTask.cancel();
            periodTask = null;
        }
    }

    private void registerItemsAdderDataListener() {
        registerListener(new Listener() {
            @EventHandler
            public void onDataLoaded(ItemsAdderLoadDataEvent event) {
                Bukkit.getScheduler().runTask(getPlugin(), () -> {
                    if (isEnabled() && isItemsAdder()) {
                        loadBlockSettings();
                    }
                });
            }
        });
    }

    /**
     * Change the value of a block in blockconfig.yml, then reload the block values so the
     * change applies to the next level calculation.
     * @param key block value key, e.g. diamond_block or zombie_spawner
     * @param value new value
     * @param world name of the world section to set it in, or null to set it in the blocks section
     * for all worlds, which removes the block from every world section
     * @return the result
     */
    public SetValueResult setBlockValue(String key, int value, @Nullable String world) {
        File file = new File(this.getDataFolder(), "blockconfig.yml");
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
            if (world == null) {
                setIn(config, "blocks", key, value);
                // The value is for all worlds now
                ConfigurationSection worlds = config.getConfigurationSection("worlds");
                if (worlds != null) {
                    for (String w : worlds.getKeys(false)) {
                        ConfigurationSection section = worlds.getConfigurationSection(w);
                        // Drop a world section this leaves empty, rather than leaving "world: {}" behind
                        if (removeFrom(section, key) && section.getKeys(false).isEmpty()) {
                            worlds.set(w, null);
                        }
                    }
                }
            } else {
                setIn(config, "worlds." + world, key, value);
            }
            config.save(file);
        } catch (IOException | InvalidConfigurationException e) {
            logError("Could not save blockconfig.yml: " + e.getMessage());
            return SetValueResult.NOT_SAVED;
        }
        return loadBlockSettings() ? SetValueResult.CHANGED : SetValueResult.NOT_RELOADED;
    }

    /**
     * Result of {@link #setBlockValue(String, int, String)}
     */
    public enum SetValueResult {
        CHANGED, NOT_SAVED, NOT_RELOADED
    }

    private static void setIn(YamlConfiguration config, String path, String key, int value) {
        ConfigurationSection section = config.isConfigurationSection(path) ? config.getConfigurationSection(path)
                : config.createSection(path);
        // Replace entries spelled with different capitals. An entry spelled the same is set where it
        // is, so the block keeps its place in the file.
        section.getKeys(false).stream().filter(k -> !k.equals(key) && k.equalsIgnoreCase(key)).toList()
                .forEach(k -> section.set(k, null));
        section.set(key, value);
    }

    /**
     * Remove a block from a section, however its name is capitalized
     * @return true if anything was removed
     */
    private static boolean removeFrom(@Nullable ConfigurationSection section, String key) {
        if (section == null) {
            return false;
        }
        List<String> keys = section.getKeys(false).stream().filter(k -> k.equalsIgnoreCase(key)).toList();
        keys.forEach(k -> section.set(k, null));
        return !keys.isEmpty();
    }

    /**
     * @param key block value key
     * @return names of the world sections in blockconfig.yml that have their own value for this block
     */
    public List<String> getWorldsWithValue(String key) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(this.getDataFolder(), "blockconfig.yml"));
        ConfigurationSection worlds = config.getConfigurationSection("worlds");
        if (worlds == null) {
            return List.of();
        }
        return worlds.getKeys(false).stream().filter(w -> {
            ConfigurationSection section = worlds.getConfigurationSection(w);
            return section != null && section.getKeys(false).stream().anyMatch(k -> k.equalsIgnoreCase(key));
        }).toList();
    }

    /**
     * @return true if the block values were loaded
     */
    private boolean loadBlockSettings() {
        // Save the default blockconfig.yml
        this.saveResource("blockconfig.yml", false);

        YamlConfiguration blockValues = new YamlConfiguration();
        try {
            File file = new File(this.getDataFolder(), "blockconfig.yml");
            blockValues.load(file);
            // Load the block config class
            blockConfig = new BlockConfig(this, blockValues, file);
            return true;
        } catch (IOException | InvalidConfigurationException e) {
            if (blockConfig == null) {
                logError("Level blockconfig.yml settings could not load! Addon disabled.");
                setState(State.DISABLED);
            } else {
                logError("Level blockconfig.yml could not be reloaded. Keeping the last valid configuration.");
            }
            return false;
        }
    }

    /**
     * Load the periodic top ten reward commands from rewards.yml
     */
    void loadRewards() {
        this.saveResource("rewards.yml", false);
        File file = new File(this.getDataFolder(), "rewards.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
            rewardsConfig = new RewardsConfig(this, yaml);
        } catch (IOException | InvalidConfigurationException e) {
            logError("Level rewards.yml could not load, so no top ten rewards will be given: " + e.getMessage());
            rewardsConfig = new RewardsConfig();
        }
    }

    /**
     * Warn if the top panel template on disk predates the top ten view icons.
     * Panel templates are not overwritten on upgrade.
     */
    private void checkTopPanelTemplate() {
        if (getSettings().getTrackedTopTenPeriods().isEmpty()) {
            return;
        }
        File file = new File(new File(this.getDataFolder(), "panels"), "top_panel.yml");
        try {
            if (file.exists() && !java.nio.file.Files.readString(file.toPath()).contains("PERIOD")) {
                logWarning("panels/top_panel.yml has no top ten view buttons (all-time, this week, last month...). "
                        + "Delete it and restart to get the new version, or add PERIOD buttons to it yourself.");
            }
        } catch (IOException e) {
            // Not important
        }
    }

    /**
     * @return the reward commands for periodic top tens
     */
    public RewardsConfig getRewardsConfig() {
        return rewardsConfig;
    }

    /**
     * @return the periodic top ten rewards manager
     */
    public PeriodRewardsManager getRewardsManager() {
        return rewardsManager;
    }

    /**
     * @return the blockConfig
     */
    public BlockConfig getBlockConfig() {
        return blockConfig;
    }

    /**
     * @return the settings
     */
    public ConfigSettings getSettings() {
        return settings;
    }

    /**
     * @return the pipeliner
     */
    public Pipeliner getPipeliner() {
        return pipeliner;
    }

    /**
     * @return the manager
     */
    public LevelsManager getManager() {
        return manager;
    }

    /**
     * Set the config settings - used for tests only
     * 
     * @param configSettings - config settings
     */
    void setSettings(ConfigSettings configSettings) {
        this.settings = configSettings;

    }

    /**
     * @return the stackersEnabled
     */
    public boolean isStackersEnabled() {
        return stackersEnabled;
    }

    /**
     * @return the advChestEnabled
     */
    public boolean isAdvChestEnabled() {
        return advChestEnabled;
    }

    /**
     * Get level from cache for a player.
     * 
     * @param targetPlayer - target player UUID
     * @return Level of player or zero if player is unknown or UUID is null
     */
    public long getIslandLevel(World world, @Nullable UUID targetPlayer) {
        return getManager().getIslandLevel(world, targetPlayer);
    }

    /**
     * Sets the player's level to a value. This will only last until the player reruns the level command
     * 
     * @param world        - world
     * @param targetPlayer - target player
     * @param level        - level
     * @deprecated This is a useless method. 
     */
    @Deprecated
    public void setIslandLevel(World world, UUID targetPlayer, long level) {
        getManager().setIslandLevel(world, targetPlayer, level);
    }

    /**
     * Zeros the initial island level
     * 
     * @param island - island
     * @param level  - initial calculated island level
     */
    /* TODO
    public void setInitialIslandLevel(@NonNull Island island, long level) {
    	getManager().setInitialIslandLevel(island, level);
    }

    /**
     * Get the initial island level
     * 
     * @param island - island
     * @return level or 0 by default
     */
    /* TODO
    public long getInitialIslandLevel(@NonNull Island island) {
    	return getManager().getInitialLevel(island);
    }*/

    /**
     * Check if island level zeroing is switched off for the game mode that owns a world.
     * Islands in such a world are not zeroed when created or reset, and any initial
     * count already stored for them is ignored.
     *
     * @param world - world, may be null
     * @return true if zeroing is disabled for the world's game mode
     */
    public boolean isZeroingDisabled(@Nullable World world) {
        if (world == null) {
            return false;
        }
        List<String> disabled = getSettings().getZeroDisabledGameModes();
        return !disabled.isEmpty() && getPlugin().getIWM().getAddon(world)
                .map(gm -> disabled.contains(gm.getDescription().getName())).orElse(false);
    }

    /**
     * Get the initial island count
     * 
     * @param island - island
     * @return count or 0 by default
     */
    public long getInitialIslandCount(@NonNull Island island) {
        return getManager().getInitialCount(island);
    }

    /**
     * Calculates a user's island
     * 
     * @param world      - the world where this island is
     * @param user       - not used! See depecration message
     * @param playerUUID - the target island member's UUID
     * @deprecated Do not use this anymore. Use
     *             getManager().calculateLevel(playerUUID, island)
     */
    @Deprecated(since = "2.3.0", forRemoval = true)
    public void calculateIslandLevel(World world, @Nullable User user, @NonNull UUID playerUUID) {
        Island island = getIslands().getIsland(world, playerUUID);
        if (island != null)
            getManager().calculateLevel(playerUUID, island);
    }

    /**
     * Provide the levels data for the target player
     * 
     * @param targetPlayer - UUID of target player
     * @return LevelsData object or null if not found. Only island levels are set!
     * @deprecated Do not use this anymore. Use {@link #getIslandLevel(World, UUID)}
     */
    /*
    @Deprecated(since = "2.3.0", forRemoval = true)
    public LevelsData getLevelsData(UUID targetPlayer) {
    	LevelsData ld = new LevelsData(targetPlayer);
    	getPlugin().getAddonsManager().getGameModeAddons().stream()
    			.filter(gm -> !settings.getGameModes().contains(gm.getDescription().getName())).forEach(gm -> {
    				if (getSettings().isZeroNewIslandLevels()) {
    					Island island = getIslands().getIsland(gm.getOverWorld(), targetPlayer);
    					if (island != null) {
    						ld.setInitialLevel(gm.getOverWorld(), this.getInitialIslandLevel(island));
    					}
    				}
    				ld.setLevel(gm.getOverWorld(), this.getIslandLevel(gm.getOverWorld(), targetPlayer));
    			});
    	return ld;
    }*/

    /**
     * @return the registeredGameModes
     */
    public List<GameModeAddon> getRegisteredGameModes() {
        return registeredGameModes;
    }

    /**
     * Check if Level addon is active in game mode
     * 
     * @param gm Game Mode Addon
     * @return true if active, false if not
     */
    public boolean isRegisteredGameMode(GameModeAddon gm) {
        return registeredGameModes.contains(gm);
    }

    /**
     * Checks if Level addon is active in world
     * 
     * @param world world
     * @return true if active, false if not
     */
    public boolean isRegisteredGameModeWorld(World world) {
        return registeredGameModes.stream().map(GameModeAddon::getOverWorld).anyMatch(w -> Util.sameWorld(world, w));
    }

    /**
     * @return the roseStackersEnabled
     */
    public boolean isRoseStackersEnabled() {
        return roseStackersEnabled;
    }

    /**
     * @return the ultimateStackerEnabled
     */
    public boolean isUltimateStackerEnabled() {
        return ultimateStackerEnabled;
    }

    /**
     * Method Level#getVisitHook returns the visitHook of this object.
     *
     * @return {@code Visit} of this object, {@code null} otherwise.
     */
    public VisitAddon getVisitHook() {
        return this.visitHook;
    }

    /**
     * Method Level#getWarpHook returns the warpHook of this object.
     *
     * @return {@code Warp} of this object, {@code null} otherwise.
     */
    public Warp getWarpHook() {
        return this.warpHook;
    }

    public boolean isItemsAdder() {
        return !getSettings().isDisableItemsAdder() && getPlugin().getHooks().getHook("ItemsAdder").isPresent();
    }

    /**
     * Returns the custom-block plugin ID for an ItemStack, checking Oraxen, Nexo,
     * ItemsAdder, and CraftEngine in that order. Returns {@code null} when the item
     * is not recognized as a custom block by any supported plugin.
     *
     * @param item the ItemStack to check (may be null)
     * @return a namespaced custom-block ID such as {@code "oraxen:my_block"},
     *         {@code "nexo:my_block"}, an ItemsAdder ID, or a CraftEngine ID
     *         (e.g. {@code "default:my_block"}), or {@code null}
     */
    @Nullable
    public String getCustomBlockId(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        // Check Oraxen
        if (getPlugin().getHooks().getHook("Oraxen").isPresent()) {
            String id = OraxenHook.getIdByItem(item);
            if (id != null) {
                return "oraxen:" + id;
            }
        }
        // Check Nexo
        if (isNexo()) {
            String id = NexoItems.idFromItem(item);
            if (id != null) {
                return "nexo:" + id;
            }
        }
        // Check ItemsAdder
        if (isItemsAdder()) {
            Optional<String> id = ItemsAdderHook.getNamespacedId(item);
            if (id.isPresent()) {
                return id.get();
            }
        }
        // Check CraftEngine — IDs are already namespaced (e.g. "mynamespace:my_block")
        if (isCraftEngine()) {
            String id = CraftEngineHook.getItemId(item);
            if (id != null) {
                return id;
            }
        }
        return null;
    }

    /**
     * @return true if the Nexo plugin is enabled and not disabled in config
     */
    public boolean isNexo() {
        return !getSettings().getDisabledPluginHooks().contains("Nexo")
                && Bukkit.getPluginManager().isPluginEnabled("Nexo");
    }

    /**
     * @return true if the CraftEngine plugin is hooked and not disabled in config
     */
    public boolean isCraftEngine() {
        return !getSettings().getDisabledPluginHooks().contains("CraftEngine")
                && getPlugin().getHooks().getHook("CraftEngine").isPresent();
    }

}
