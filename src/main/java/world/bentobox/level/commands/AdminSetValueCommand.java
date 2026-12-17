package world.bentobox.level.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.bukkit.World;
import org.eclipse.jdt.annotation.Nullable;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.commands.ConfirmableCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.Level;

/**
 * Sets the value of a block in blockconfig.yml from in game or the console, e.g.
 * {@code /bsbadmin setvalue diamond_block 500 [world]}.
 */
public class AdminSetValueCommand extends ConfirmableCommand {

    private static final String REF = "admin.level.setvalue.";
    private static final String BLOCK = "[block]";

    private final Level addon;

    public AdminSetValueCommand(Level addon, CompositeCommand parent) {
        super(parent, "setvalue");
        this.addon = addon;
    }

    @Override
    public void setup() {
        this.setPermission("admin.level.setvalue");
        this.setOnlyPlayer(false);
        this.setParametersHelp(REF + "parameters");
        this.setDescription(REF + "description");
    }

    @Override
    public boolean canExecute(User user, String label, List<String> args) {
        if (args.size() != 2 && args.size() != 3) {
            showHelp(this, user);
            return false;
        }
        if (!addon.getBlockConfig().isValidKey(key(args.get(0)))) {
            user.sendMessage(REF + "unknown-block", BLOCK, args.get(0));
            return false;
        }
        if (!isInt(args.get(1))) {
            user.sendMessage(REF + "invalid-value");
            return false;
        }
        if (args.size() == 3 && findWorld(args.get(2)) == null) {
            user.sendMessage(REF + "unknown-world", TextVariables.NAME, args.get(2));
            return false;
        }
        return true;
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        String key = key(args.get(0));
        int value = Integer.parseInt(args.get(1));
        World world = args.size() == 3 ? findWorld(args.get(2)) : null;
        askConfirmation(user, prompt(user, key, value, world), () -> setValue(user, key, value, world));
        return true;
    }

    /**
     * Util.isInteger accepts a trailing dot, such as "5.", without parsing it, so parse here
     * to make sure execute can.
     */
    private static boolean isInt(String arg) {
        try {
            Integer.parseInt(arg);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Says what the command is going to do
     */
    String prompt(User user, String key, int value, @Nullable World world) {
        List<String> lines = new ArrayList<>();
        String number = String.valueOf(value);
        if (world == null) {
            lines.add(user.getTranslation(REF + "confirm-all", BLOCK, key, TextVariables.NUMBER, number));
            List<String> sections = addon.getWorldsWithValue(key);
            if (!sections.isEmpty()) {
                lines.add(user.getTranslation(REF + "confirm-removes", "[worlds]", String.join(", ", sections)));
            }
        } else {
            lines.add(user.getTranslation(REF + "confirm-world", BLOCK, key, TextVariables.NUMBER, number,
                    TextVariables.NAME, world.getName()));
            lines.add(user.getTranslation(REF + (world.getEnvironment() == World.Environment.NORMAL ? "overworld-note"
                    : "dimension-note")));
        }
        lines.add(user.getTranslation(REF + "next-calculation"));
        return String.join("\n", lines);
    }

    void setValue(User user, String key, int value, @Nullable World world) {
        switch (addon.setBlockValue(key, value, world == null ? null : world.getName())) {
        case CHANGED -> user.sendMessage(REF + "changed", BLOCK, key, TextVariables.NUMBER, String.valueOf(value));
        case NOT_RELOADED -> user.sendMessage(REF + "not-reloaded");
        case NOT_SAVED -> user.sendMessage(REF + "not-saved");
        }
    }

    /**
     * Minecraft names are stored lower case and without the minecraft namespace. Other
     * namespaces keep their spelling.
     */
    static String key(String arg) {
        String key = arg.regionMatches(true, 0, "minecraft:", 0, 10) ? arg.substring(10) : arg;
        return key.contains(":") ? key : key.toLowerCase(Locale.ENGLISH);
    }

    private List<World> gameModeWorlds() {
        World world = getWorld();
        return Stream.of(world, getIWM().getNetherWorld(world), getIWM().getEndWorld(world)).filter(Objects::nonNull)
                .toList();
    }

    @Nullable
    private World findWorld(String name) {
        return gameModeWorlds().stream().filter(w -> w.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    @Override
    public Optional<List<String>> tabComplete(User user, String alias, List<String> args) {
        String lastArg = !args.isEmpty() ? args.get(args.size() - 1) : "";
        // args holds the label first, so the block is the second entry and the world the fourth
        if (args.size() == 2) {
            return Optional.of(Util.tabLimit(new ArrayList<>(addon.getBlockConfig().getBlockNames()), lastArg));
        }
        if (args.size() == 4) {
            return Optional.of(Util.tabLimit(new ArrayList<>(gameModeWorlds().stream().map(World::getName).toList()),
                    lastArg));
        }
        return Optional.empty();
    }
}
