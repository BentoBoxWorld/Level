package world.bentobox.level.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.Level;

/**
 * Sets the value of a block in blockconfig.yml from in game, e.g.
 * {@code /bsbadmin setvalue diamond_block 500}.
 */
public class AdminSetValueCommand extends CompositeCommand {

    private static final String REF = "admin.level.setvalue.";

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
        if (args.size() != 2) {
            showHelp(this, user);
            return false;
        }
        if (!addon.getBlockConfig().isValidKey(key(args.get(0)))) {
            user.sendMessage(REF + "unknown-block", "[block]", args.get(0));
            return false;
        }
        if (!Util.isInteger(args.get(1), true)) {
            user.sendMessage(REF + "invalid-value");
            return false;
        }
        return true;
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        String key = key(args.get(0));
        int value = Integer.parseInt(args.get(1));
        Integer old = addon.getBlockConfig().getBlockValues().get(key);
        if (!addon.setBlockValue(key, value)) {
            user.sendMessage(REF + "not-saved");
            return false;
        }
        user.sendMessage(REF + "changed", "[block]", key, TextVariables.NUMBER, old == null ? "-" : String.valueOf(old),
                "[new_number]", String.valueOf(value));
        return true;
    }

    /**
     * Block values are stored lower case and without the minecraft namespace.
     */
    private static String key(String arg) {
        String key = arg.toLowerCase(Locale.ENGLISH);
        return key.startsWith("minecraft:") ? key.substring(10) : key;
    }

    @Override
    public Optional<List<String>> tabComplete(User user, String alias, List<String> args) {
        String lastArg = !args.isEmpty() ? args.get(args.size() - 1) : "";
        // args holds the label first, so the block is the second entry
        if (args.size() == 2) {
            return Optional.of(Util.tabLimit(new ArrayList<>(addon.getBlockConfig().getBlockValues().keySet()), lastArg));
        }
        return Optional.empty();
    }
}
