package world.bentobox.level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.Database;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.managers.RanksManager;
import world.bentobox.bentobox.util.Util;
import world.bentobox.level.config.RewardsConfig;
import world.bentobox.level.config.RewardsConfig.Recipients;
import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.objects.PendingRewards;
import world.bentobox.level.objects.PeriodTopTen;

/**
 * Runs the reward commands from rewards.yml when a periodic top ten ends.
 * Commands for players who are offline are saved and run when they next log in.
 *
 * @author tastybento
 */
public class PeriodRewardsManager {

    private static final String COMMAND_TYPE = "Level top ten reward";

    private final Level addon;
    private final Database<PendingRewards> handler;
    // Cache of pending rewards. Only used on the main thread.
    private final Map<String, PendingRewards> cache = new HashMap<>();

    public PeriodRewardsManager(Level addon) {
        this.addon = addon;
        this.handler = new Database<>(addon, PendingRewards.class);
    }

    /**
     * Run the reward commands for the final standings of a period. Safe to call
     * from any thread; the commands are run on the main thread.
     * @param world world
     * @param result final standings
     */
    public void giveRewards(@NonNull World world, @NonNull PeriodTopTen result) {
        TopTenPeriod period = result.getPeriod();
        RewardsConfig config = addon.getRewardsConfig();
        if (period == null || config == null) {
            return;
        }
        // Work out the commands for each recipient now, while the standings are fresh
        Map<UUID, List<PendingRewards.Reward>> toRun = new HashMap<>();
        List<PeriodTopTen.Entry> ranking = result.getRanking();
        for (int i = 0; i < ranking.size(); i++) {
            int place = i + 1;
            PeriodTopTen.Entry entry = ranking.get(i);
            List<String> commands = config.getCommands(period, place);
            if (commands.isEmpty() || entry.owner() == null) {
                continue;
            }
            List<String> resolved = commands.stream()
                    .map(c -> c.replace("[rank]", String.valueOf(place))
                            .replace("[gain]", addon.getManager().formatLevel(entry.gain()))
                            .replace("[period]", result.getPeriodId())
                            .replace("[world]", world.getName()))
                    .toList();
            String ownerName = entry.ownerName() == null ? "" : entry.ownerName();
            for (UUID uuid : getRecipients(config.getRecipients(), entry)) {
                toRun.computeIfAbsent(uuid, k -> new ArrayList<>()).add(new PendingRewards.Reward(ownerName, resolved));
            }
        }
        if (toRun.isEmpty()) {
            return;
        }
        Runnable task = () -> toRun.forEach(this::runOrQueue);
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(addon.getPlugin(), task);
        }
    }

    private Set<UUID> getRecipients(Recipients recipients, PeriodTopTen.Entry entry) {
        Set<UUID> result = new LinkedHashSet<>();
        UUID owner = UUID.fromString(entry.owner());
        result.add(owner);
        if (recipients == Recipients.MEMBERS) {
            addon.getIslands().getIslandById(entry.islandId()).map(Island::getMembers).ifPresent(members -> members
                    .forEach((uuid, rank) -> {
                        if (rank >= RanksManager.MEMBER_RANK) {
                            result.add(uuid);
                        }
                    }));
        }
        return result;
    }

    private void runOrQueue(UUID uuid, List<PendingRewards.Reward> rewards) {
        User user = User.getInstance(uuid);
        if (user.isOnline()) {
            rewards.forEach(r -> Util.runCommands(user, r.ownerName(), r.commands(), COMMAND_TYPE));
        } else {
            PendingRewards pending = getPending(uuid.toString());
            pending.getRewards().addAll(rewards);
            handler.saveObjectAsync(pending);
        }
    }

    private PendingRewards getPending(String id) {
        return cache.computeIfAbsent(id, k -> {
            PendingRewards loaded = handler.objectExists(k) ? handler.loadObject(k) : null;
            return loaded == null ? new PendingRewards(k) : loaded;
        });
    }

    /**
     * Run any rewards waiting for this player. Call on the main thread when they log in.
     * @param user player
     */
    public void runPending(@NonNull User user) {
        String id = user.getUniqueId().toString();
        if (!cache.containsKey(id) && !handler.objectExists(id)) {
            return;
        }
        PendingRewards pending = getPending(id);
        List<PendingRewards.Reward> rewards = new ArrayList<>(pending.getRewards());
        cache.remove(id);
        handler.deleteID(id);
        rewards.forEach(r -> Util.runCommands(user, r.ownerName(), r.commands(), COMMAND_TYPE));
    }
}
