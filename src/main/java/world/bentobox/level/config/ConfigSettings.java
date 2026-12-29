package world.bentobox.level.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import world.bentobox.bentobox.BentoBox;
import world.bentobox.bentobox.api.configuration.ConfigComment;
import world.bentobox.bentobox.api.configuration.ConfigEntry;
import world.bentobox.bentobox.api.configuration.ConfigObject;
import world.bentobox.bentobox.api.configuration.StoreAt;

@StoreAt(filename="config.yml", path="addons/Level")
@ConfigComment("Level Configuration [version]")
@ConfigComment("")
public class ConfigSettings implements ConfigObject {
    @ConfigComment("")
    @ConfigComment("Disabled Game Mode Addons")
    @ConfigComment("Level will NOT hook into these game mode addons.")
    @ConfigEntry(path = "disabled-game-modes")
    private List<String> gameModes = Collections.emptyList();

    @ConfigComment("")
    @ConfigComment("Disable ItemsAdder support")
    @ConfigComment("This will ignore ItemsAdder even if it is installed and not use it. Do not set this to true unless you know what you are doing.")
    @ConfigEntry(path = "disabled-itemsadder")
    private boolean disableItemsAdder = false;

    @ConfigComment("")
    @ConfigComment("When executing level command from console, should a report be shown?")
    @ConfigEntry(path = "log-report-to-console")
    private boolean logReportToConsole = true;
    
    @ConfigComment("")
    @ConfigComment("Number of concurrent island calculations")
    @ConfigComment("If your CPU can handle it, you can run parallel island calcs if there are more than one in the queue")
    @ConfigEntry(path = "concurrent-island-calcs")
    private int concurrentIslandCalcs = 1;

    @ConfigComment("")
    @ConfigComment("Island level calculation timeout in minutes.")
    @ConfigComment("If an island takes longer that this time to calculate, then the calculation will abort.")
    @ConfigComment("Generally, calculation should only take a few seconds, so if this ever triggers then something is not right.")
    @ConfigEntry(path = "calculation-timeout")
    private int calculationTimeout = 5;


    @ConfigComment("")
    @ConfigComment("Zero island levels on new island or island reset")
    @ConfigComment("If true, Level will calculate the starter island's level and remove it from any future level calculations.")
    @ConfigComment("If false, the player's starter island blocks will count towards their level.")
    @ConfigComment("This will reduce CPU if false.")
    @ConfigEntry(path = "zero-new-island-levels")
    private boolean zeroNewIslandLevels = true;

    @ConfigComment("")
    @ConfigComment("Game modes where island levels are not zeroed")
    @ConfigComment("Zeroing suits void worlds, where the only blocks present at the start are the starter island.")
    @ConfigComment("In worlds with generated terrain, e.g. CaveBlock, it is better to give natural blocks a")
    @ConfigComment("value of 0 for that world in blockconfig.yml and list the game mode here.")
    @ConfigComment("Islands in these game modes are not zeroed, and any initial count already recorded for")
    @ConfigComment("them is ignored. Has no effect if zero-new-island-levels is false.")
    @ConfigEntry(path = "zero-disabled-game-modes")
    private List<String> zeroDisabledGameModes = new ArrayList<>();

    @ConfigComment("")
    @ConfigComment("Donations-only mode")
    @ConfigComment("If true, the island block scan is skipped entirely and the island level")
    @ConfigComment("is computed only from blocks donated via /island donate. This removes the")
    @ConfigComment("per-recalculation CPU cost of scanning the island.")
    @ConfigComment("The /island detail command is not registered in this mode, since there")
    @ConfigComment("are no scanned blocks to break down. /island level still works and reports")
    @ConfigComment("the level based on donated blocks.")
    @ConfigEntry(path = "donations-only")
    private boolean donationsOnly = false;


    @ConfigComment("")
    @ConfigComment("Periodic top tens")
    @ConfigComment("Ranks islands by the levels they gained in a period, so newer players can compete")
    @ConfigComment("without resetting the world. List the periods to track: DAILY, WEEKLY, MONTHLY.")
    @ConfigComment("Periods use the server's time zone. An island's gain counts from its last level")
    @ConfigComment("calculation before the period started, so enabling 'login' below keeps gains up to date.")
    @ConfigComment("When a period ends, the final standings are saved and the commands in rewards.yml are run.")
    @ConfigComment("Use an empty list [] to turn periodic top tens off.")
    @ConfigEntry(path = "top-ten-periods")
    private List<String> topTenPeriods = new ArrayList<>(List.of("WEEKLY", "MONTHLY"));

    @ConfigComment("")
    @ConfigComment("Top ten view shown first by /island top")
    @ConfigComment("Options: ALL_TIME, TODAY, YESTERDAY, THIS_WEEK, LAST_WEEK, THIS_MONTH, LAST_MONTH")
    @ConfigComment("Players switch views with the icons in panels/top_panel.yml.")
    @ConfigComment("A view for a period that is not tracked above falls back to ALL_TIME.")
    @ConfigEntry(path = "top-ten-default-view")
    private String topTenDefaultView = "ALL_TIME";

    @ConfigComment("")
    @ConfigComment("Calculate island level on login")
    @ConfigComment("This silently calculates the player's island level when they login")
    @ConfigComment("This applies to all islands the player has on the server, e.g., BSkyBlock, AcidIsland")
    @ConfigEntry(path = "login")
    private boolean calcOnLogin = false;

    @ConfigComment("")
    @ConfigComment("Include nether island in level calculations.")
    @ConfigComment("Warning: Enabling this mid-game will give players with an island a jump in")
    @ConfigComment("island level. New islands will be correctly zeroed.")
    @ConfigEntry(path = "nether")
    private boolean nether = false;

    @ConfigComment("")
    @ConfigComment("Include end island in level calculations.")
    @ConfigComment("Warning: Enabling this mid-game will give players with an island a jump in")
    @ConfigComment("island level. New islands will be correctly zeroed.")
    @ConfigEntry(path = "end")
    private boolean end = false;

    @ConfigComment("")
    @ConfigComment("Include chest contents in level calculations.")
    @ConfigComment("Will count blocks in chests or containers.")
    @ConfigEntry(path = "include-chests")
    private boolean includeChests = false;

    @ConfigComment("")
    @ConfigComment("Underwater block multiplier")
    @ConfigComment("If blocks are below sea-level, they can have a higher value. e.g. 2x")
    @ConfigComment("Promotes under-water development if there is a sea. Value can be fractional.")
    @ConfigEntry(path = "underwater")
    private double underWaterMultiplier = 1.0;

    @ConfigComment("")
    @ConfigComment("Value of one island level. Default 100. Minimum value is 1.")
    @ConfigEntry(path = "levelcost")
    private long levelCost = 100;

    @ConfigComment("")
    @ConfigComment("Island level calculation formula")
    @ConfigComment("blocks - the sum total of all block values, less any death penalty")
    @ConfigComment("level_cost - in a linear equation, the value of one level")
    @ConfigComment("island_members - the number of members on the island team (useful for handicap/fairness systems)")
    @ConfigComment("This formula can include +,-,*,/,sqrt,^,sin,cos,tan,log (natural log) and brackets, which must be closed. Result will always be rounded to a long integer")
    @ConfigComment("for example, an alternative non-linear option could be: 3 * sqrt(blocks / level_cost)")
    @ConfigComment("To implement a handicap by team size: blocks / level_cost / island_members")
    @ConfigEntry(path = "level-calc")
    private String levelCalc = "blocks / level_cost";

    @ConfigComment("")
    @ConfigComment("Cooldown between level requests in seconds")
    @ConfigEntry(path = "levelwait")
    private int levelWait = 60;

    @ConfigComment("")
    @ConfigComment("Death penalty")
    @ConfigComment("How many block values the island will lose per death.")
    @ConfigComment("Default value of 100 means that for every death, the island will lose 1 level (if levelcost is 100)")
    @ConfigComment("Deaths are tracked per island: only deaths that happen in the island's space count against it,")
    @ConfigComment("and they stay with the island even if the player later leaves the team.")
    @ConfigComment("The per-player count is capped by the deaths max setting in the GameModeAddon's config.yml,")
    @ConfigComment("and deaths are only recorded if deaths counted is enabled there.")
    @ConfigComment("The game mode's admin deaths commands (set/add/remove/reset) also change the island's deaths.")
    @ConfigComment("Set and reset also clear deaths left by former members and deaths carried over from older versions.")
    @ConfigComment("Set to zero to not use this feature")
    @ConfigEntry(path = "deathpenalty")
    private int deathPenalty = 100;

    @ConfigComment("Deprecated - no longer used for level calculation, which now always counts all deaths")
    @ConfigComment("that occurred on the island. Only read once, when migrating legacy per-world death counts:")
    @ConfigComment("if true the migrated count is the sum of all team members' deaths, otherwise the owner's deaths.")
    @ConfigEntry(path = "sumteamdeaths")
    private boolean sumTeamDeaths = false;


    @ConfigComment("Shorthand island level")
    @ConfigComment("Shows large level values rounded down, e.g., 10,345 -> 10k")
    @ConfigEntry(path = "shorthand")
    private boolean shorthand = false;

    @ConfigComment("Shorthand units")
    @ConfigEntry(path = "units.kilo")
    private String kilo = "k";
    @ConfigEntry(path = "units.mega")
    private String mega = "M";
    @ConfigEntry(path = "units.giga")
    private String giga = "G";
    @ConfigEntry(path = "units.tera")
    private String tera = "T";

    @ConfigComment("")
    @ConfigComment("Include Shulker Box content in chests in level calculations.")
    @ConfigComment("Will count blocks in Shulker Boxes inside of chests.")
    @ConfigComment("NOTE: include-chests needs to be enabled for this to work!.")
    @ConfigEntry(path = "include-shulkers-in-chest")
    private boolean includeShulkersInChest = false;

    @ConfigComment("")
    @ConfigComment("Disables hooking with other plugins.")
    @ConfigComment("Example: disabled-plugin-hooks: [UltimateStacker, RoseStacker]")
    @ConfigEntry(path = "disabled-plugin-hooks")
    private List<String> disabledPluginHooks = new ArrayList<>();


    /**
     * @return the gameModes
     */
    public List<String> getGameModes() {
        return gameModes;
    }


    /**
     * @param gameModes the gameModes to set
     */
    public void setGameModes(List<String> gameModes) {
        this.gameModes = gameModes;
    }

    /**
     * @return the calcOnLogin
     */
    public boolean isCalcOnLogin() {
        return calcOnLogin;
    }


    /**
     * @param calcOnLogin the calcOnLogin to set
     */
    public void setCalcOnLogin(boolean calcOnLogin) {
        this.calcOnLogin = calcOnLogin;
    }


    /**
     * @return the nether
     */
    public boolean isNether() {
        return nether;
    }


    /**
     * @param nether the nether to set
     */
    public void setNether(boolean nether) {
        this.nether = nether;
    }


    /**
     * @return the end
     */
    public boolean isEnd() {
        return end;
    }


    /**
     * @param end the end to set
     */
    public void setEnd(boolean end) {
        this.end = end;
    }


    /**
     * @return the underWaterMultiplier
     */
    public double getUnderWaterMultiplier() {
        return underWaterMultiplier;
    }


    /**
     * @param underWaterMultiplier the underWaterMultiplier to set
     */
    public void setUnderWaterMultiplier(double underWaterMultiplier) {
        this.underWaterMultiplier = underWaterMultiplier;
    }


    /**
     * @return the levelCost
     */
    public long getLevelCost() {
        if (levelCost < 1) {
            levelCost = 1;
            BentoBox.getInstance().logError("levelcost in config.yml cannot be less than 1. Setting to 1.");
        }
        return levelCost;
    }


    /**
     * @param levelCost the levelCost to set
     */
    public void setLevelCost(long levelCost) {
        this.levelCost = levelCost;
    }


    /**
     * @return the levelCalc
     */
    public String getLevelCalc() {
        return levelCalc;
    }


    /**
     * @param levelCalc the levelCalc to set
     */
    public void setLevelCalc(String levelCalc) {
        this.levelCalc = levelCalc;
    }


    /**
     * @return the levelWait
     */
    public int getLevelWait() {
        if (levelWait < 0) {
            BentoBox.getInstance().logError("levelwait must be at least 0");
            levelWait = 0;
        }
        return levelWait;
    }


    /**
     * @param levelWait the levelWait to set
     */
    public void setLevelWait(int levelWait) {
        this.levelWait = levelWait;
    }


    /**
     * @return the deathPenalty
     */
    public int getDeathPenalty() {
        return deathPenalty;
    }


    /**
     * @param deathPenalty the deathPenalty to set
     */
    public void setDeathPenalty(int deathPenalty) {
        this.deathPenalty = deathPenalty;
    }


    /**
     * @return the sumTeamDeaths
     * @deprecated deaths are now tracked per island; this setting is only read when
     *             migrating legacy per-world death counts
     */
    @Deprecated(since = "2.29.0")
    public boolean isSumTeamDeaths() {
        return sumTeamDeaths;
    }


    /**
     * @param sumTeamDeaths the sumTeamDeaths to set
     */
    public void setSumTeamDeaths(boolean sumTeamDeaths) {
        this.sumTeamDeaths = sumTeamDeaths;
    }


    /**
     * @return the shorthand
     */
    public boolean isShorthand() {
        return shorthand;
    }


    /**
     * @param shorthand the shorthand to set
     */
    public void setShorthand(boolean shorthand) {
        this.shorthand = shorthand;
    }


    /**
     * @return the includeChests
     */
    public boolean isIncludeChests() {
        return includeChests;
    }


    /**
     * @param includeChests the includeChests to set
     */
    public void setIncludeChests(boolean includeChests) {
        this.includeChests = includeChests;
    }


    /**
     * @return the concurrentIslandCalcs
     */
    public int getConcurrentIslandCalcs() {
        if (concurrentIslandCalcs < 1) concurrentIslandCalcs = 1;
        return concurrentIslandCalcs;
    }


    /**
     * @param concurrentIslandCalcs the concurrentIslandCalcs to set
     */
    public void setConcurrentIslandCalcs(int concurrentIslandCalcs) {
        if (concurrentIslandCalcs < 1) concurrentIslandCalcs = 1;
        this.concurrentIslandCalcs = concurrentIslandCalcs;
    }


    /**
     * The raw config value. Use {@link #getTrackedTopTenPeriods()} for the parsed periods.
     * BentoBox reads and writes config fields through this getter and setter, so they
     * must use the field's type.
     * @return the period names from the config
     */
    public List<String> getTopTenPeriods() {
        return topTenPeriods;
    }

    /**
     * @param topTenPeriods the period names to track, e.g. WEEKLY
     */
    public void setTopTenPeriods(List<String> topTenPeriods) {
        this.topTenPeriods = topTenPeriods;
    }

    /**
     * @return the periods tracked for periodic top tens, in config order without duplicates
     */
    public List<TopTenPeriod> getTrackedTopTenPeriods() {
        if (topTenPeriods == null) {
            return Collections.emptyList();
        }
        return topTenPeriods.stream().map(TopTenPeriod::fromString).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * The raw config value. Use {@link #getDefaultTopTenView()} for the parsed view.
     * @return the default view name from the config
     */
    public String getTopTenDefaultView() {
        return topTenDefaultView;
    }

    /**
     * @param topTenDefaultView the default view name, e.g. ALL_TIME
     */
    public void setTopTenDefaultView(String topTenDefaultView) {
        this.topTenDefaultView = topTenDefaultView;
    }

    /**
     * @return the view /island top opens with. Views for untracked periods fall back to ALL_TIME.
     */
    public TopTenView getDefaultTopTenView() {
        TopTenView view = TopTenView.fromString(topTenDefaultView);
        if (view == null || (view.getPeriod() != null && !getTrackedTopTenPeriods().contains(view.getPeriod()))) {
            return TopTenView.ALL_TIME;
        }
        return view;
    }

    /**
     * @return the zeroNewIslandLevels
     */
    public boolean isZeroNewIslandLevels() {
        return zeroNewIslandLevels;
    }


    /**
     * @return the names of game modes whose islands are not zeroed
     */
    public List<String> getZeroDisabledGameModes() {
        return zeroDisabledGameModes == null ? Collections.emptyList() : zeroDisabledGameModes;
    }

    /**
     * @param zeroDisabledGameModes the names of game modes whose islands are not zeroed
     */
    public void setZeroDisabledGameModes(List<String> zeroDisabledGameModes) {
        this.zeroDisabledGameModes = zeroDisabledGameModes;
    }

    /**
     * @param zeroNewIslandLevels the zeroNewIslandLevels to set
     */
    public void setZeroNewIslandLevels(boolean zeroNewIslandLevels) {
        this.zeroNewIslandLevels = zeroNewIslandLevels;
    }


    /**
     * @return the calculationTimeout
     */
    public int getCalculationTimeout() {
        return calculationTimeout;
    }


    /**
     * @param calculationTimeout the calculationTimeout to set
     */
    public void setCalculationTimeout(int calculationTimeout) {
        this.calculationTimeout = calculationTimeout;
    }
    
    
    /**
     * @return logReportToConsole
     */
    public boolean isLogReportToConsole() {
        return logReportToConsole;
    }
    
    
    /**
     * @param logReportToConsole if logReportToConsole should be shown on console
     */
    public void setLogReportToConsole(boolean logReportToConsole) {
        this.logReportToConsole = logReportToConsole;
    }

    /**
     * @return includeShulkersInChest
     */
    public boolean isIncludeShulkersInChest() {
        return includeShulkersInChest;
    }

    /**
     * @param includeShulkersInChest the includeChests to set
     */
    public void setIncludeShulkersInChest(boolean includeShulkersInChest) {
        this.includeShulkersInChest = includeShulkersInChest;
    }

    public List<String> getDisabledPluginHooks() {
        return disabledPluginHooks;
    }

    public void setDisabledPluginHooks(List<String> disabledPluginHooks) {
        this.disabledPluginHooks = disabledPluginHooks;
    }

    /**
     * @return the kilo
     */
    public String getKilo() {
        return Objects.requireNonNullElse(kilo, "k");
    }

    /**
     * @param kilo the kilo to set
     */
    public void setKilo(String kilo) {
        this.kilo = kilo;
    }

    /**
     * @return the mega
     */
    public String getMega() {
        return Objects.requireNonNullElse(mega, "M");
    }

    /**
     * @param mega the mega to set
     */
    public void setMega(String mega) {
        this.mega = mega;
    }

    /**
     * @return the giga
     */
    public String getGiga() {
        return Objects.requireNonNullElse(giga, "G");
    }

    /**
     * @param giga the giga to set
     */
    public void setGiga(String giga) {
        this.giga = giga;
    }

    /**
     * @return the tera
     */
    public String getTera() {
        return Objects.requireNonNullElse(tera, "T");
    }

    /**
     * @param tera the tera to set
     */
    public void setTera(String tera) {
        this.tera = tera;
    }

    /**
     * @return the disableItemsAdder
     */
    public boolean isDisableItemsAdder() {
        return disableItemsAdder;
    }

    /**
     * @param disableItemsAdder the disableItemsAdder to set
     */
    public void setDisableItemsAdder(boolean disableItemsAdder) {
        this.disableItemsAdder = disableItemsAdder;
    }

    /**
     * @return true if donations-only mode is enabled (block scan skipped, level
     *         computed from donations only, /island detail disabled)
     */
    public boolean isDonationsOnly() {
        return donationsOnly;
    }

    /**
     * @param donationsOnly the donationsOnly to set
     */
    public void setDonationsOnly(boolean donationsOnly) {
        this.donationsOnly = donationsOnly;
    }
}
