package world.bentobox.level.commands;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.Level;
import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.config.TopTenView;
import world.bentobox.level.panels.TopLevelPanel;

/**
 * Shows the final standings of the last finished period, e.g.
 * {@code /island top last month}.
 *
 * @author tastybento
 */
public class IslandTopLastCommand extends CompositeCommand {

    private final Level addon;

    public IslandTopLastCommand(Level addon, CompositeCommand parent) {
        super(parent, "last");
        this.addon = addon;
    }

    @Override
    public void setup() {
        setPermission("island.top");
        setParametersHelp("island.top.last.parameters");
        setDescription("island.top.last.description");
        setOnlyPlayer(true);
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        if (args.size() > 1) {
            showHelp(this, user);
            return false;
        }
        TopTenView view;
        if (args.isEmpty()) {
            view = getDefaultView();
        } else {
            TopTenPeriod period = TopTenPeriod.fromString(args.get(0));
            if (!addon.getManager().isTracked(period)) {
                showHelp(this, user);
                return false;
            }
            view = TopTenView.of(period, true);
        }
        TopLevelPanel.openPanel(this.addon, user, this.getWorld(), this.getPermissionPrefix(), view);
        return true;
    }

    /**
     * The view shown when no period is given: the default view if it is a last-period
     * view, otherwise the last period of the longest tracked period
     * @return view
     */
    TopTenView getDefaultView() {
        TopTenView def = addon.getSettings().getDefaultTopTenView();
        if (def.isLast()) {
            return def;
        }
        return addon.getManager().getTrackedPeriods().stream().max(Comparator.naturalOrder())
                .map(p -> TopTenView.of(p, true)).orElse(TopTenView.ALL_TIME);
    }

    @Override
    public Optional<List<String>> tabComplete(User user, String alias, List<String> args) {
        String lastArg = !args.isEmpty() ? args.get(args.size() - 1) : "";
        List<String> options = addon.getManager().getTrackedPeriods().stream().map(p -> switch (p) {
        case DAILY -> "day";
        case WEEKLY -> "week";
        case MONTHLY -> "month";
        }).toList();
        return Optional.of(Util.tabLimit(options, lastArg));
    }
}
