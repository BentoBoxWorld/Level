package world.bentobox.level;

import static org.mockito.ArgumentMatchers.contains;
import static org.junit.Assert.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import dev.lone.itemsadder.api.ItemsAdder;
import world.bentobox.bentobox.Settings;
import world.bentobox.bentobox.api.addons.Addon.State;
import world.bentobox.bentobox.api.addons.AddonDescription;
import world.bentobox.bentobox.api.addons.GameModeAddon;
import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.DatabaseSetup.DatabaseType;
import world.bentobox.bentobox.hooks.ItemsAdderHook;
import world.bentobox.bentobox.managers.AddonsManager;
import world.bentobox.bentobox.managers.CommandsManager;
import world.bentobox.bentobox.managers.FlagsManager;
import world.bentobox.bentobox.managers.HooksManager;
import world.bentobox.bentobox.managers.PlaceholdersManager;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.config.BlockConfig;
import world.bentobox.level.config.ConfigSettings;
import world.bentobox.level.listeners.IslandActivitiesListeners;
import world.bentobox.level.listeners.JoinLeaveListener;

/**
 * @author tastybento
 *
 */
class LevelTest extends CommonTestSetup {

	private static File jFile;
	@Mock
	private User user;
	@Mock
	private FlagsManager fm;
	@Mock
	private GameModeAddon gameMode;
	@Mock
	private AddonsManager am;

	@Mock
	private Settings pluginSettings;

	private Level addon;

	@Mock
	private Logger logger;
	@Mock
	private PlaceholdersManager phm;
	@Mock
	private CompositeCommand cmd;
	@Mock
	private CompositeCommand adminCmd;

	@Mock
	private BlockConfig blockConfig;
    @Mock
    private HooksManager hm;
    private MockedStatic<ItemsAdderHook> itemsAdderMock;

	@BeforeAll
	protected static void beforeClass() throws IOException {
		// Make the addon jar
		jFile = new File("addon.jar");
		// Copy over config file from src folder
		Path fromPath = Paths.get("src/main/resources/config.yml");
		Path path = Paths.get("config.yml");
		Files.copy(fromPath, path, StandardCopyOption.REPLACE_EXISTING);
		// Copy over block config file from src folder
		fromPath = Paths.get("src/main/resources/blockconfig.yml");
		path = Paths.get("blockconfig.yml");
		Files.copy(fromPath, path, StandardCopyOption.REPLACE_EXISTING);
		// Copy over rewards file from src folder
		Path rewardsPath = Paths.get("rewards.yml");
		Files.copy(Paths.get("src/main/resources/rewards.yml"), rewardsPath, StandardCopyOption.REPLACE_EXISTING);
		try (JarOutputStream tempJarOutputStream = new JarOutputStream(new FileOutputStream(jFile))) {
			// Added the new files to the jar.
			for (Path p : List.of(Paths.get("config.yml"), path, rewardsPath, Paths.get("panels/top_panel.yml"),
					Paths.get("panels/detail_panel.yml"), Paths.get("panels/value_panel.yml"),
					Paths.get("panels/donation_panel.yml"))) {
				try (FileInputStream fis = new FileInputStream(Paths.get("src/main/resources").resolve(p).toFile())) {
					byte[] buffer = new byte[1024];
					int bytesRead = 0;
					JarEntry entry = new JarEntry(p.toString());
					tempJarOutputStream.putNextEntry(entry);
					while ((bytesRead = fis.read(buffer)) != -1) {
						tempJarOutputStream.write(buffer, 0, bytesRead);
					}
				}
			}
		}
	}

	/**
	 * @throws java.lang.Exception
	 */
	@Override
    @BeforeEach
	protected void setUp() throws Exception {
        super.setUp();
        when(plugin.getHooks()).thenReturn(hm);

		// The database type has to be created one line before the thenReturn() to work!
		DatabaseType value = DatabaseType.JSON;
		when(plugin.getSettings()).thenReturn(pluginSettings);
		when(pluginSettings.getDatabaseType()).thenReturn(value);

        // ItemsAdderHook
        itemsAdderMock = Mockito.mockStatic(ItemsAdderHook.class, Mockito.RETURNS_MOCKS);
        itemsAdderMock.when(() -> ItemsAdderHook.isInRegistry(anyString())).thenReturn(true);
		// Command manager
		CommandsManager cm = mock(CommandsManager.class);
		when(plugin.getCommandsManager()).thenReturn(cm);

		// Player
		// Sometimes use Mockito.withSettings().verboseLogging()
		when(user.isOp()).thenReturn(false);
		uuid = UUID.randomUUID();
		when(user.getUniqueId()).thenReturn(uuid);
		when(user.getPlayer()).thenReturn(p);
		when(user.getName()).thenReturn("tastybento");
		User.setPlugin(plugin);

		// Player has island to begin with
		when(im.getIsland(Mockito.any(), Mockito.any(UUID.class))).thenReturn(island);

		// Locales
		// Return the reference (USE THIS IN THE FUTURE)
		when(user.getTranslation(Mockito.anyString()))
				.thenAnswer((Answer<String>) invocation -> invocation.getArgument(0, String.class));


        // Util
        mockedUtil.when(() -> Util.inTest()).thenReturn(true);

		// Addon
		addon = new Level();
		File dataFolder = new File("addons/Level");
		addon.setDataFolder(dataFolder);
		addon.setFile(jFile);
		AddonDescription desc = new AddonDescription.Builder("bentobox", "Level", "1.3").description("test")
				.authors("tastybento").build();
		addon.setDescription(desc);
		addon.setSettings(new ConfigSettings());
		// Addons manager
		when(plugin.getAddonsManager()).thenReturn(am);
		// One game mode
		when(am.getGameModeAddons()).thenReturn(Collections.singletonList(gameMode));
		AddonDescription desc2 = new AddonDescription.Builder("bentobox", "BSkyBlock", "1.3").description("test")
				.authors("tasty").build();
		when(gameMode.getDescription()).thenReturn(desc2);
		when(gameMode.getOverWorld()).thenReturn(world);

		// Player command
		@NonNull
		Optional<CompositeCommand> opCmd = Optional.of(cmd);
		when(gameMode.getPlayerCommand()).thenReturn(opCmd);
		// Admin command
		Optional<CompositeCommand> opAdminCmd = Optional.of(adminCmd);
		when(gameMode.getAdminCommand()).thenReturn(opAdminCmd);

		// Flags manager
		when(plugin.getFlagsManager()).thenReturn(fm);
		when(fm.getFlags()).thenReturn(Collections.emptyList());

		// placeholders
		when(plugin.getPlaceholdersManager()).thenReturn(phm);

	}

	/**
	 * @throws java.lang.Exception
	 */
	@Override
	@AfterEach
	protected void tearDown() throws Exception {
        // Some tests write their own block config
        new File(addon.getDataFolder(), "blockconfig.yml").delete();
        super.tearDown();
		deleteAll(new File("database"));
	}

	@AfterAll
	protected static void cleanUp() throws Exception {
		new File("addon.jar").delete();
		new File("config.yml").delete();
		new File("blockconfig.yml").delete();
		new File("rewards.yml").delete();
		deleteAll(new File("addons"));
	}

	/**
     * Test method for {@link world.bentobox.level.Level#allLoaded()
     */
	@Test
    void testAllLoaded() {
	    mockedBukkit.when(() -> Bukkit.getWorld("acidisland_world")).thenReturn(null);
        addon.allLoaded();
		verify(plugin).log("[Level] Level hooking into BSkyBlock");
        verify(cmd, times(5)).getAddon(); // 5 commands
		verify(adminCmd, times(6)).getAddon(); // Six commands
		// Placeholders
		verify(phm).registerPlaceholder(eq(addon), eq("bskyblock_island_level"), any());
		verify(phm).registerPlaceholder(eq(addon), eq("bskyblock_visited_island_level"), any());
		verify(phm).registerPlaceholder(eq(addon), eq("bskyblock_points_to_next_level"), any());
		for (int i = 1; i < 11; i++) {
			verify(phm).registerPlaceholder(eq(addon), eq("bskyblock_top_name_" + i), any());
			verify(phm).registerPlaceholder(eq(addon), eq("bskyblock_top_value_" + i), any());
		}
		// Commands
		verify(am).registerListener(eq(addon), any(IslandActivitiesListeners.class));
		verify(am).registerListener(eq(addon), any(JoinLeaveListener.class));

        verify(plugin).log("[Level] Level Addon: No such world in blockconfig.yml : acidisland_world");

	}

    @Test
    void testSetBlockValueSavesAndReloads() {
        mockedBukkit.when(() -> Bukkit.getWorld("acidisland_world")).thenReturn(null);
        addon.allLoaded();

        assertEquals(Level.SetValueResult.CHANGED, addon.setBlockValue("diamond_block", 500, null));

        assertEquals(Integer.valueOf(500), addon.getBlockConfig().getBlockValues().get("diamond_block"));
        YamlConfiguration saved = YamlConfiguration.loadConfiguration(new File(addon.getDataFolder(), "blockconfig.yml"));
        assertEquals(500, saved.getInt("blocks.diamond_block"));
    }

    @Test
    void testSetBlockValueForAllWorldsRemovesWorldEntries() throws IOException {
        File file = new File(addon.getDataFolder(), "blockconfig.yml");
        YamlConfiguration config = new YamlConfiguration();
        config.set("blocks.DIAMOND_BLOCK", 100);
        config.set("worlds.world_a.diamond_block", 7);
        config.set("worlds.world_a.dirt", 2);
        config.set("worlds.world_b.Diamond_Block", 8);
        config.createSection("worlds.world_c");
        config.save(file);
        assertEquals(List.of("world_a", "world_b"), addon.getWorldsWithValue("diamond_block"));

        addon.setBlockValue("diamond_block", 500, null);

        YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
        assertEquals(500, saved.getInt("blocks.diamond_block"));
        assertEquals(Set.of("dirt"), saved.getConfigurationSection("worlds.world_a").getKeys(false));
        // world_b only had this block, so the section is removed rather than left empty
        assertFalse(saved.contains("worlds.world_b"));
        // An empty section that did not list the block is left alone
        assertTrue(saved.isConfigurationSection("worlds.world_c"));
        assertTrue(addon.getWorldsWithValue("diamond_block").isEmpty());
    }

    @Test
    void testSetBlockValueKeepsTheBlocksPlaceInTheFile() throws IOException {
        File file = new File(addon.getDataFolder(), "blockconfig.yml");
        YamlConfiguration config = new YamlConfiguration();
        config.set("blocks.dirt", 1);
        config.set("blocks.diamond_block", 100);
        config.set("blocks.stone", 1);
        config.save(file);

        addon.setBlockValue("diamond_block", 500, null);

        YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
        assertEquals(500, saved.getInt("blocks.diamond_block"));
        assertEquals(List.of("dirt", "diamond_block", "stone"),
                List.copyOf(saved.getConfigurationSection("blocks").getKeys(false)).subList(0, 3));
    }

    @Test
    void testSetBlockValueForOneWorld() throws IOException {
        File file = new File(addon.getDataFolder(), "blockconfig.yml");
        YamlConfiguration config = new YamlConfiguration();
        config.set("blocks.diamond_block", 100);
        config.save(file);

        addon.setBlockValue("diamond_block", 500, "world_a");

        YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
        assertEquals(100, saved.getInt("blocks.diamond_block"));
        assertEquals(500, saved.getInt("worlds.world_a.diamond_block"));
    }

    @Test
    void testItemsAdderItemsAreLoadedWhenDataBecomesAvailable() throws Exception {
        String itemId = "test_pack:donation_token";
        String unknownId = "test_pack:unknown_token";
        String unknownListing = "[Level] Unknown listing in blocks section: " + unknownId;
        YamlConfiguration config = new YamlConfiguration();
        config.set("blocks." + itemId, 7);
        config.set("blocks." + unknownId, 13);
        config.save(new File(addon.getDataFolder(), "blockconfig.yml"));

        addon.setState(State.ENABLED);
        when(hm.getHook("ItemsAdder")).thenReturn(Optional.of(mock(ItemsAdderHook.class)));
        itemsAdderMock.when(() -> ItemsAdderHook.isInRegistry(anyString())).thenReturn(false);

        mockedBukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        // Keep the registered listeners so the event can be delivered to them directly
        List<Listener> listeners = new ArrayList<>();
        doAnswer(invocation -> {
            listeners.add(invocation.getArgument(1));
            return null;
        }).when(am).registerListener(eq(addon), any(Listener.class));

        try (MockedStatic<ItemsAdder> itemsAdder = Mockito.mockStatic(ItemsAdder.class);
                MockedStatic<CustomStack> customItems = Mockito.mockStatic(CustomStack.class);
                MockedStatic<ItemsAdderLoadDataEvent> itemEvents = Mockito.mockStatic(ItemsAdderLoadDataEvent.class)) {
            ItemsAdderLoadDataEvent loaded = mock(ItemsAdderLoadDataEvent.class);
            itemsAdder.when(ItemsAdder::areItemsLoaded).thenReturn(false);

            addon.allLoaded();

            assertNull(addon.getBlockConfig().getValue(world, itemId));
            verify(plugin, never()).logError("[Level] Unknown listing in blocks section: " + itemId);
            verify(plugin, never()).logError(unknownListing);

            itemsAdder.when(ItemsAdder::areItemsLoaded).thenReturn(true);
            customItems.when(() -> CustomStack.isInRegistry(itemId)).thenReturn(true);
            callEvent(listeners, loaded);

            ArgumentCaptor<Runnable> reload = ArgumentCaptor.forClass(Runnable.class);
            verify(sch).runTask(eq(plugin), reload.capture());
            reload.getValue().run();

            assertEquals(Integer.valueOf(7), addon.getBlockConfig().getValue(world, itemId));
            assertNull(addon.getBlockConfig().getValue(world, unknownId));
            verify(plugin).logError(unknownListing);
            verify(plugin, never()).logError("[Level] Unknown listing in blocks section: " + itemId);
        }
    }

    /**
     * Deliver an event to every {@code @EventHandler} method that accepts it, as Bukkit's
     * plugin manager would, without needing a MockBukkit mock plugin.
     */
    private static void callEvent(List<Listener> listeners, Event event) throws ReflectiveOperationException {
        int delivered = 0;
        for (Listener listener : listeners) {
            for (Method method : listener.getClass().getMethods()) {
                if (method.isAnnotationPresent(EventHandler.class) && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isInstance(event)) {
                    method.setAccessible(true);
                    method.invoke(listener, event);
                    delivered++;
                }
            }
        }
        assertTrue(delivered > 0, "No listener handled " + event.getClass().getSimpleName());
    }

	/**
	 * Test method for {@link world.bentobox.level.Level#isZeroingDisabled(org.bukkit.World)}.
	 */
	@Test
	void testIsZeroingDisabled() {
		when(iwm.getAddon(world)).thenReturn(Optional.of(gameMode));
		// Nothing listed
		assertEquals(false, addon.isZeroingDisabled(world));
		// Another game mode listed
		addon.getSettings().setZeroDisabledGameModes(java.util.List.of("CaveBlock"));
		assertEquals(false, addon.isZeroingDisabled(world));
		// This game mode listed
		addon.getSettings().setZeroDisabledGameModes(java.util.List.of("CaveBlock", "BSkyBlock"));
		assertEquals(true, addon.isZeroingDisabled(world));
		// Null world and a world that belongs to no game mode
		assertEquals(false, addon.isZeroingDisabled(null));
		when(iwm.getAddon(world)).thenReturn(Optional.empty());
		assertEquals(false, addon.isZeroingDisabled(world));
	}

	/**
	 * Test method for {@link world.bentobox.level.Level#getSettings()}.
	 */
	@Test
	void testGetSettings() {
		addon.onEnable();
		ConfigSettings s = addon.getSettings();
		assertEquals(100, s.getLevelCost());
	}

	/**
	 * Donations-only mode must not register the IslandDetailCommand, so we expect
	 * four player commands instead of the usual five.
	 */
	@Test
	void testAllLoadedDonationsOnlySkipsDetailCommand() {
		mockedBukkit.when(() -> Bukkit.getWorld("acidisland_world")).thenReturn(null);
		addon.getSettings().setDonationsOnly(true);
		addon.allLoaded();
		// 4 player commands (level, top, value, donate) — no detail
		verify(cmd, times(4)).getAddon();
		// Admin command count is unchanged
		verify(adminCmd, times(6)).getAddon();
	}

	private void loadWithFormula(String formula) throws IOException {
		File config = new File(addon.getDataFolder(), "config.yml");
		config.getParentFile().mkdirs();
		String yaml = Files.readString(Paths.get("src/main/resources/config.yml"));
		Files.writeString(config.toPath(), yaml.replace("level-calc: blocks / level_cost", "level-calc: " + formula));
		try {
			addon.onLoad();
			assertEquals(formula, addon.getSettings().getLevelCalc());
		} finally {
			config.delete();
		}
	}

	/**
	 * An invalid level formula is reported when the config loads
	 */
	@Test
	void testOnLoadInvalidFormula() throws IOException {
		loadWithFormula("sqrt(blocks / level_cost");
		verify(plugin).logError(contains("level-calc in config.yml is not valid"));
	}

	/**
	 * A valid level formula is not reported
	 */
	@Test
	void testOnLoadValidFormula() throws IOException {
		loadWithFormula("3 * sqrt(blocks / level_cost)");
		verify(plugin, never()).logError(contains("level-calc"));
	}
}
